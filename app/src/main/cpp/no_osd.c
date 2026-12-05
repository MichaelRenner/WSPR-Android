/* The optional Fortran OSD decoder is deliberately not linked in this port.
 * Upstream disables it by default. Fail loudly rather than emit fabricated data
 * if an unexpected code path enables it. */
#include <stdio.h>
#include <stdlib.h>
void osdwspr_(float *a, unsigned char *b, int *c, unsigned char *d, int *e, float *f) {
    (void)a; (void)b; (void)c; (void)d; (void)e; (void)f;
    fputs("OSD is not supported in this build\n", stderr);
    exit(EXIT_FAILURE);
}
