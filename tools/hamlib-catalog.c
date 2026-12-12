#include <jni.h>
#include <hamlib/rig.h>
#include <stdio.h>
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
JNIEXPORT jstring JNICALL Java_de_dd0ul_wspr_HamlibCatalog_nativeRead(JNIEnv *env, jobject self, jint model, jstring endpoint) {
    (void)self;
    char result[256];
    RIG *rig = rig_init(model);
    if (!rig) return (*env)->NewStringUTF(env, "ERROR: rig_init");
    const char *path = (*env)->GetStringUTFChars(env, endpoint, NULL);
    if (!path) { rig_cleanup(rig); return NULL; }
    int rc = RIG_OK;
    if (*path) rc = rig_set_conf(rig, rig_token_lookup(rig, "rig_pathname"), path);
    (*env)->ReleaseStringUTFChars(env, endpoint, path);
    if (rc == RIG_OK) rc = rig_open(rig);
    if (rc == RIG_OK) {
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
        rig_close(rig);
    } else snprintf(result, sizeof(result), "ERROR: open/config=%d (%s)", rc, rigerror(rc));
    rig_cleanup(rig);
    return (*env)->NewStringUTF(env, result);
}
