#include <jni.h>
#include <hamlib/rig.h>
#include <stdio.h>
#include <stdarg.h>
#include <string.h>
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
struct catalog { JNIEnv *env; jobject list; jmethodID add; };
static int model(const struct rig_caps *caps, void *data) {
    struct catalog *c = data;
    char row[1024];
    snprintf(row, sizeof(row), "%d\t%s\t%s", (int)caps->rig_model, caps->mfg_name, caps->model_name);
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

/* Read-only CAT API. No setters, PTT or tuner calls are exposed. */
JNIEXPORT jstring JNICALL Java_de_dd0ul_wspr_HamlibCatalog_nativeRead(JNIEnv *env, jobject self, jint model, jstring endpoint, jobject observer) {
    (void)self;
    char result[256];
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
        do {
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
        if (!test || f != RIG_OK || freq <= 0 || (*env)->ExceptionCheck(env)) break;
        jstring sample = (*env)->NewStringUTF(env, result);
        if (!sample) break;
        jboolean keep = (*env)->CallBooleanMethod(env, observer, test, sample);
        (*env)->DeleteLocalRef(env, sample);
        if ((*env)->ExceptionCheck(env) || !keep) break;
        } while (1);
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
