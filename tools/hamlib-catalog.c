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
