#include <jni.h>
#include <hamlib/rig.h>
#include <stdio.h>
#include <stdarg.h>
#include <string.h>
#include <math.h>
struct trace_buffer { char text[24000]; size_t used; };
static int capture_trace(enum rig_debug_level_e level, rig_ptr_t arg, const char *fmt, va_list ap) {
    (void)level;
    struct trace_buffer *t = arg;
    size_t left = sizeof(t->text) - t->used;
    if (left <= 1) return 0;
    int n = vsnprintf(t->text + t->used, left, fmt, ap);
    if (n > 0) t->used += (size_t)n < left ? (size_t)n : left - 1;
    return n;
}
/* Use one coherent regional profile, never merge TX permissions from regions.
 * Like Hamlib, prefer the first RX list; use the corresponding TX list. */
static void default_ranges(const struct rig_caps *caps, const freq_range_t **rx, const freq_range_t **tx) {
    const freq_range_t *r[] = {caps->rx_range_list1, caps->rx_range_list2, caps->rx_range_list3,
        caps->rx_range_list4, caps->rx_range_list5};
    const freq_range_t *t[] = {caps->tx_range_list1, caps->tx_range_list2, caps->tx_range_list3,
        caps->tx_range_list4, caps->tx_range_list5};
    for (int i = 0; i < 5; ++i) {
        if (!RIG_IS_FRNG_END(r[i][0])) { *rx = r[i]; *tx = t[i]; return; }
    }
    *rx = r[0]; *tx = t[0];
}
static int range_supports(const freq_range_t *ranges, freq_t start, freq_t end, rmode_t mode) {
    for (int i = 0; i < HAMLIB_FRQRANGESIZ && !RIG_IS_FRNG_END(ranges[i]); ++i)
        if ((ranges[i].modes & mode) && ranges[i].startf <= start && ranges[i].endf >= end)
            return 1;
    return 0;
}
/* Serialize only modes supported by the existing WSPR audio path. */
static void append_ranges(char *row, size_t size, const freq_range_t *ranges) {
    size_t used = strlen(row);
    if (used + 1 >= size) return;
    row[used++] = '\t'; row[used] = 0;
    for (int i = 0; i < HAMLIB_FRQRANGESIZ && !RIG_IS_FRNG_END(ranges[i]); ++i) {
        int mask = ((ranges[i].modes & RIG_MODE_USB) ? 1 : 0) |
                   ((ranges[i].modes & RIG_MODE_PKTUSB) ? 2 : 0);
        if (!mask) continue;
        int n = snprintf(row + used, size - used, "%.0f,%.0f,%d;", (double)ranges[i].startf, (double)ranges[i].endf, mask);
        if (n < 0 || (size_t)n >= size - used) break;
        used += (size_t)n;
    }
}
static int serial_model(const struct rig_caps *caps) {
    return caps->port_type == RIG_PORT_SERIAL;
}
static int cat_ptt(const struct rig_caps *caps) {
    return serial_model(caps) && caps->set_ptt && caps->get_ptt &&
        (caps->ptt_type == RIG_PTT_RIG || caps->ptt_type == RIG_PTT_RIG_MICDATA);
}
struct catalog { JNIEnv *env; jobject list; jmethodID add; };
static int model(const struct rig_caps *caps, void *data) {
    struct catalog *c = data;
    char row[16384];
    const freq_range_t *rx, *tx;
    default_ranges(caps, &rx, &tx);
    snprintf(row, sizeof(row), "%d\t%s\t%s", (int)caps->rig_model, caps->mfg_name, caps->model_name);
    append_ranges(row, sizeof(row), rx);
    append_ranges(row, sizeof(row), tx);
    size_t used = strlen(row);
    snprintf(row + used, sizeof(row) - used, "\t%d\t%d\t%d\t%d\t%d\t%d\t%d", serial_model(caps), cat_ptt(caps),
        caps->serial_rate_max, caps->serial_data_bits, caps->serial_stop_bits, (int)caps->serial_parity, (int)caps->serial_handshake);
    jstring s = (*c->env)->NewStringUTF(c->env, row);
    if (!s) return 0;
    (*c->env)->CallBooleanMethod(c->env, c->list, c->add, s);
    (*c->env)->DeleteLocalRef(c->env, s);
    return !(*c->env)->ExceptionCheck(c->env);
}
JNIEXPORT jobject JNICALL Java_de_dd0ul_wspr_HamlibCatalog_nativeModels(JNIEnv *env, jobject self) {
    (void)self;
    jclass cls = (*env)->FindClass(env, "java/util/ArrayList");
    if (!cls) return NULL;
    jmethodID ctor = (*env)->GetMethodID(env, cls, "<init>", "()V");
    jmethodID add = (*env)->GetMethodID(env, cls, "add", "(Ljava/lang/Object;)Z");
    if (!ctor || !add) return NULL;
    jobject list = (*env)->NewObject(env, cls, ctor);
    if (!list) return NULL;
    rig_set_debug(RIG_DEBUG_NONE);
    if (rig_load_all_backends() != RIG_OK) return list;
    struct catalog c = {env, list, add};
    rig_list_foreach(model, &c);
    return list;
}

/* Match RfPower.verified in Kotlin. The target is a WSPR dBm value
 * converted to the nearest integer milliwatt before it reaches this bridge. */
static int wspr_power_class(unsigned int mw) {
    if (!mw) return -1;
    double dbm = 10.0 * log10((double)mw);
    double best_error = 1e9;
    int best = -1;
    for (int p = 0; p <= 60; ++p) {
        if (p % 10 != 0 && p % 10 != 3 && p % 10 != 7) continue;
        double error = fabs(p - dbm);
        if (error < best_error) { best_error = error; best = p; }
    }
    return best;
}
static int rf_power_verified(unsigned int requested, unsigned int actual) {
    return requested > 0 && actual > 0 &&
        (unsigned long long)actual * 10 <= (unsigned long long)requested * 11 &&
        wspr_power_class(requested) == wspr_power_class(actual);
}

/* CAT capabilities, not a model allow-list, govern PTT. */
static int icom_data_model(int model) {
    return model == 3073 || model == 3078 || model == 3085 || model == 3087;
}
/* Explicit RX tuning; PTT commands use the same session below. */
static void tune_thd74(RIG *rig, jlong target, char *out, size_t size) {
    int rx_target = (target >= 100000 && target <= 54000000 - 1500) ||
        (target >= 144000000 && target <= 146000000 - 1500) ||
        (target >= 430000000 && target <= 440000000 - 1500);
    if (strcmp(rig->caps->model_name, "TH-D74") != 0 || !rx_target) {
        snprintf(out, size, "Tune failed: unsupported RX target"); return;
    }
    vfo_t vfo = RIG_VFO_NONE;
    int rc = rig_get_vfo(rig, &vfo);
    if (rc != RIG_OK || vfo != RIG_VFO_B) {
        snprintf(out, size, "Tune failed: select Band B and VFO on the radio"); return;
    }
    shortfreq_t step = 0;
    rc = rig_get_ts(rig, RIG_VFO_B, &step);
    if (rc != RIG_OK || step <= 0) {
        snprintf(out, size, "Tune failed: cannot read tuning step (%d)", rc); return;
    }
    if (target % step != 0) {
        snprintf(out, size, "Tune failed: select a fine tuning step for %lld Hz (current %ld Hz)",
                 (long long)target, (long)step); return;
    }
    rc = rig_set_freq(rig, RIG_VFO_B, (freq_t)target);
    if (rc != RIG_OK) {
        snprintf(out, size, "Tune failed: set frequency (%d)", rc); return;
    }
    rmode_t mode = RIG_MODE_NONE;
    pbwidth_t width = 0;
    rc = rig_get_mode(rig, RIG_VFO_B, &mode, &width);
    if (rc != RIG_OK || mode != RIG_MODE_USB) {
        rc = rig_set_mode(rig, RIG_VFO_B, RIG_MODE_USB, RIG_PASSBAND_NOCHANGE);
        if (rc != RIG_OK) {
            snprintf(out, size, "Tune failed: set USB mode (%d)", rc); return;
        }
    }
    freq_t actual = 0;
    mode = RIG_MODE_NONE;
    int f = rig_get_freq(rig, RIG_VFO_B, &actual);
    int m = rig_get_mode(rig, RIG_VFO_B, &mode, &width);
    if (f == RIG_OK && m == RIG_OK && actual == (freq_t)target && mode == RIG_MODE_USB)
        snprintf(out, size, "Tuned and verified: %.0f Hz / USB", (double)actual);
    else snprintf(out, size, "Tune not verified: %.0f Hz / %s (frequency=%d mode=%d)",
                  (double)actual, rig_strrmode(mode), f, m);
}

JNIEXPORT jstring JNICALL Java_de_dd0ul_wspr_HamlibCatalog_nativeRead(JNIEnv *env, jobject self, jint model, jstring endpoint, jobject observer, jobject tune, jobject tuneResult) {
    (void)self;
    char result[256] = "";
    RIG *rig = rig_init(model);
    if (!rig) return (*env)->NewStringUTF(env, "ERROR: rig_init");
    const char *path = (*env)->GetStringUTFChars(env, endpoint, NULL);
    if (!path) { rig_cleanup(rig); return NULL; }
    struct trace_buffer trace = {{0}, 0};
    rig_set_debug_callback(capture_trace, &trace);
    rig_set_debug(RIG_DEBUG_TRACE);
    int rc = RIG_OK;
    if (*path) rc = rig_set_conf(rig, rig_token_lookup(rig, "rig_pathname"), path);
    (*env)->ReleaseStringUTFChars(env, endpoint, path);
    if (rc == RIG_OK) rc = rig_open(rig);
    if (rc == RIG_OK) {
        jmethodID test = observer ? (*env)->GetMethodID(env, (*env)->GetObjectClass(env, observer), "test", "(Ljava/lang/Object;)Z") : NULL;
        jmethodID next = tune ? (*env)->GetMethodID(env, (*env)->GetObjectClass(env, tune), "getAsLong", "()J") : NULL;
        jmethodID report = tuneResult ? (*env)->GetMethodID(env, (*env)->GetObjectClass(env, tuneResult), "accept", "(Ljava/lang/Object;)V") : NULL;
        if (next && report) rig_set_cache_timeout_ms(rig, HAMLIB_CACHE_ALL, 0);
        int ptt_requested = 0;
        do {
        if (next && report && !(*env)->ExceptionCheck(env)) {
            jlong target = (*env)->CallLongMethod(env, tune, next);
            if ((*env)->ExceptionCheck(env)) break;
            if (target == -100004) {
                /* Route preflight: leave the live connection idle until keying is requested. */
                if (!test) break;
                jstring sample = (*env)->NewStringUTF(env, result);
                if (!sample) break;
                jboolean keep = (*env)->CallBooleanMethod(env, observer, test, sample);
                (*env)->DeleteLocalRef(env, sample);
                if ((*env)->ExceptionCheck(env) || !keep) break;
                continue;
            }
            if (target != 0) {
                char status[256];
                if (target == -100001 || target == -100002 || target == -100003) {
                    int rc = -RIG_EINVAL;
                    ptt_t actual = RIG_PTT_OFF;
                    if (cat_ptt(rig->caps) && observer) {
                        rc = RIG_OK;
                        if (target != -100003) {
                            ptt_t wanted = target == -100001 ?
                                (rig->caps->ptt_type == RIG_PTT_RIG_MICDATA ? RIG_PTT_ON_DATA : RIG_PTT_ON)
                                : RIG_PTT_OFF;
                            if (wanted != RIG_PTT_OFF && model != 1051) {
                                rc = rig_get_ptt(rig, RIG_VFO_CURR, &actual);
                                if (rc == RIG_OK && actual != RIG_PTT_OFF) rc = -RIG_EIO;
                            }
                            if (rc == RIG_OK) {
                                if (wanted != RIG_PTT_OFF) ptt_requested = 1;
                                rc = rig_set_ptt(rig, RIG_VFO_CURR, wanted);
                            }
                        }
                        if (rc == RIG_OK) rc = rig_get_ptt(rig, RIG_VFO_CURR, &actual);
                        if (rc == RIG_OK && target != -100003 &&
                            ((actual != RIG_PTT_OFF) != (target == -100001))) rc = -RIG_EIO;
                        if (rc != RIG_OK && ptt_requested) {
                            rig_set_ptt(rig, RIG_VFO_CURR, RIG_PTT_OFF);
                        }
                        if (rc == RIG_OK && actual == RIG_PTT_OFF) ptt_requested = 0;
                    }
                    if (rc == RIG_OK) snprintf(status, sizeof(status), "PTT: %s", actual == RIG_PTT_OFF ? "OFF" : "ON");
                    else snprintf(status, sizeof(status), "PTT failed (%d): %s", rc, rigerror(rc));
                } else if (target < 0) {
                    unsigned int requested = (unsigned int)(-target), actual = 0, predicted = 0;
                    freq_t hz = 0;
                    rmode_t mode = RIG_MODE_NONE;
                    pbwidth_t width = 0;
                    value_t level = {0};
                    float normalized = 0;
                    int rc = cat_ptt(rig->caps) && requested <= 100000 ? rig_get_freq(rig, RIG_VFO_CURR, &hz) : -RIG_EINVAL;
                    if (rc == RIG_OK) rc = rig_get_mode(rig, RIG_VFO_CURR, &mode, &width);
                    if (rc == RIG_OK) rc = rig_mW2power(rig, &normalized, requested, hz, mode);
                    if (rc == RIG_OK && normalized >= 0 && normalized <= 1) {
                        rc = rig_power2mW(rig, &predicted, normalized, hz, mode);
                        if (rc == RIG_OK && !rf_power_verified(requested, predicted)) rc = -RIG_EINVAL;
                        if (rc == RIG_OK) {
                            level.f = normalized;
                            rc = rig_set_level(rig, RIG_VFO_CURR, RIG_LEVEL_RFPOWER, level);
                            if (rc == RIG_OK) rc = rig_get_level(rig, RIG_VFO_CURR, RIG_LEVEL_RFPOWER, &level);
                            if (rc == RIG_OK) rc = rig_power2mW(rig, &actual, level.f, hz, mode);
                        }
                    } else if (rc == RIG_OK) rc = -RIG_EINVAL;
                    if (rc == RIG_OK && rf_power_verified(requested, actual))
                        snprintf(status, sizeof(status), "RF power requested %.3f W / readback %.3f W", requested / 1000.0, actual / 1000.0);
                    else if (rc == RIG_OK)
                        snprintf(status, sizeof(status), "RF power not verified: requested %.3f W / readback %.3f W", requested / 1000.0, actual / 1000.0);
                    else snprintf(status, sizeof(status), "RF power setting failed (%d): %s", rc, rigerror(rc));
                } else if (strcmp(rig->caps->model_name, "TH-D74") == 0) {
                    /* Hamlib omits Band B HF RX; dedicated tuner checks range, VFO, step and readback. */
                    tune_thd74(rig, target, status, sizeof(status));
                } else if (serial_model(rig->caps) && target >= 100000 && target <= 500000000) {
                    const freq_range_t *rx, *tx;
                    default_ranges(rig->caps, &rx, &tx);
                    rmode_t wanted_mode = icom_data_model(model) ? RIG_MODE_PKTUSB : RIG_MODE_USB;
                    if (!range_supports(rx, target, target + 1500, wanted_mode))
                        wanted_mode = wanted_mode == RIG_MODE_USB ? RIG_MODE_PKTUSB : RIG_MODE_USB;
                    int f = range_supports(rx, target, target + 1500, wanted_mode)
                        ? rig_set_freq(rig, RIG_VFO_CURR, (freq_t)target) : -RIG_EINVAL;
                    int m = f == RIG_OK ? rig_set_mode(rig, RIG_VFO_CURR, wanted_mode, RIG_PASSBAND_NOCHANGE) : f;
                    freq_t actual = 0;
                    rmode_t mode = RIG_MODE_NONE;
                    pbwidth_t width = 0;
                    int rf = rig_get_freq(rig, RIG_VFO_CURR, &actual);
                    int rm = rig_get_mode(rig, RIG_VFO_CURR, &mode, &width);
                    if (f == RIG_OK && m == RIG_OK && rf == RIG_OK && rm == RIG_OK && actual == (freq_t)target && mode == wanted_mode)
                        snprintf(status, sizeof(status), "Tuned and verified: %.0f Hz / %s", (double)actual, rig_strrmode(mode));
                    else snprintf(status, sizeof(status), "Tune not verified: %.0f Hz (set=%d/%d read=%d/%d)", (double)actual, f, m, rf, rm);
                } else snprintf(status, sizeof(status), "Tune failed: unsupported RX target");
                jstring msg = (*env)->NewStringUTF(env, status);
                if (!msg) break;
                (*env)->CallVoidMethod(env, tuneResult, report, msg);
                (*env)->DeleteLocalRef(env, msg);
                if ((*env)->ExceptionCheck(env)) break;
            }
        }
        /* While we own PTT, avoid frequency/mode/power polling on the keyed rig.
         * The observer receives the last RX sample; the next command verifies PTT
         * or releases it, on the same live Hamlib/USB session. */
        if (ptt_requested && test && !(*env)->ExceptionCheck(env)) {
            jstring sample = (*env)->NewStringUTF(env, result);
            if (!sample) break;
            jboolean keep = (*env)->CallBooleanMethod(env, observer, test, sample);
            (*env)->DeleteLocalRef(env, sample);
            if ((*env)->ExceptionCheck(env) || !keep) break;
            continue;
        }
        freq_t freq = 0;
        rmode_t mode = RIG_MODE_NONE;
        pbwidth_t width = 0;
        int f = rig_get_freq(rig, RIG_VFO_CURR, &freq);
        int m = rig_get_mode(rig, RIG_VFO_CURR, &mode, &width);
        if (f == RIG_OK && freq > 0 && m == RIG_OK)
            snprintf(result, sizeof(result), "%.0f Hz / %s / %ld Hz", (double)freq, rig_strrmode(mode), (long)width);
        else if (f == RIG_OK && freq > 0)
            snprintf(result, sizeof(result), "%.0f Hz / MODE ERROR %d: %s", (double)freq, m, rigerror(m));
        else snprintf(result, sizeof(result), "ERROR: frequency=%d (%s), mode=%d (%s)", f, rigerror(f), m, rigerror(m));
        /* Read configured RF power, not instantaneous forward power. */
        if (f == RIG_OK && freq > 0 && m == RIG_OK && cat_ptt(rig->caps)) {
            value_t level = {0};
            unsigned int mw = 0;
            int lp = rig_get_level(rig, RIG_VFO_CURR, RIG_LEVEL_RFPOWER, &level);
            int pw = lp == RIG_OK ? rig_power2mW(rig, &mw, level.f, freq, mode) : lp;
            size_t used = strlen(result);
            if (lp == RIG_OK && pw == RIG_OK)
                snprintf(result + used, sizeof(result) - used, " / RF power: %.3f W", mw / 1000.0);
            else if (lp == RIG_OK)
                snprintf(result + used, sizeof(result) - used, " / RF power raw: %.6f (conversion %d)", (double)level.f, pw);
            else
                snprintf(result + used, sizeof(result) - used, " / RF power read error (%d)", lp);
        }
        if (!test || f != RIG_OK || freq <= 0 || (*env)->ExceptionCheck(env)) break;
        jstring sample = (*env)->NewStringUTF(env, result);
        if (!sample) break;
        jboolean keep = (*env)->CallBooleanMethod(env, observer, test, sample);
        (*env)->DeleteLocalRef(env, sample);
        if ((*env)->ExceptionCheck(env) || !keep) break;
        } while (1);
        if (ptt_requested) {
            for (int attempt = 0; attempt < 3; ++attempt) {
                ptt_t actual = RIG_PTT_ON;
                if (rig_set_ptt(rig, RIG_VFO_CURR, RIG_PTT_OFF) == RIG_OK &&
                    rig_get_ptt(rig, RIG_VFO_CURR, &actual) == RIG_OK && actual == RIG_PTT_OFF) {
                    ptt_requested = 0; break;
                }
            }
            if (ptt_requested) snprintf(result, sizeof(result), "ERROR: PTT OFF not confirmed before disconnect");
            if (report && !(*env)->ExceptionCheck(env)) {
                jstring msg = (*env)->NewStringUTF(env, ptt_requested ? "PTT cleanup: failed" : "PTT cleanup: OFF");
                if (msg) {
                    (*env)->CallVoidMethod(env, tuneResult, report, msg);
                    (*env)->DeleteLocalRef(env, msg);
                }
            }
        }
        rig_close(rig);
    } else snprintf(result, sizeof(result), "ERROR: open/config=%d (%s)", rc, rigerror(rc));
    rig_cleanup(rig);
    rig_set_debug(RIG_DEBUG_NONE);
    rig_set_debug_callback(NULL, NULL);
    if ((*env)->ExceptionCheck(env)) return NULL;
    char output[24576];
    for (size_t i = 0; i < trace.used; ++i) {
        unsigned char c = (unsigned char)trace.text[i];
        if (c >= 127 || (c < 32 && c != '\n' && c != '\r' && c != '\t')) trace.text[i] = '?';
    }
    snprintf(output, sizeof(output), "%s\n\nHamlib trace:\n%s", result, trace.text);
    return (*env)->NewStringUTF(env, output);
}
