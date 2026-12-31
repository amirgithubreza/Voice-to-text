#include <jni.h>
#include <stdlib.h>
#include <string.h>
#include "tinyasr.h"
JNIEXPORT jlong JNICALL Java_app_voxmitis_Main_load(JNIEnv *e, jobject o, jbyteArray a, jbyteArray v) {
  char err[256];
  jbyte *pa = (*e)->GetByteArrayElements(e, a, 0), *pv = (*e)->GetByteArrayElements(e, v, 0);
  tinyasr_models *m = tinyasr_load((uint8_t *)pa, (*e)->GetArrayLength(e, a), (uint8_t *)pv, (*e)->GetArrayLength(e, v), err, sizeof err);
  (*e)->ReleaseByteArrayElements(e, a, pa, JNI_ABORT);
  (*e)->ReleaseByteArrayElements(e, v, pv, JNI_ABORT);
  return (jlong)m;
}
JNIEXPORT jbyteArray JNICALL Java_app_voxmitis_Main_run(JNIEnv *e, jobject o, jlong m, jfloatArray pcm) {
  jfloat *p = (*e)->GetFloatArrayElements(e, pcm, 0);
  tinyasr_file *f = tinyasr_file_new((tinyasr_models *)m, p, (*e)->GetArrayLength(e, pcm), "fa", 0);
  (*e)->ReleaseFloatArrayElements(e, pcm, p, JNI_ABORT);
  char *out = calloc(1, 1); size_t len = 0; const char *s;
  while ((s = tinyasr_file_next(f))) { size_t n = strlen(s); out = realloc(out, len + n + 2);
    memcpy(out + len, s, n); len += n; out[len++] = '\n'; out[len] = 0; }
  tinyasr_file_free(f);
  jbyteArray r = (*e)->NewByteArray(e, len);
  (*e)->SetByteArrayRegion(e, r, 0, len, (jbyte *)out);
  free(out); return r;
}
