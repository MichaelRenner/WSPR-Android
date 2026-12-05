/* Independent of the Android encoder: upstream wsprsim_utils generates symbols.
 * Generate a synthetic 750 Hz IQ slot with the same layout as the Kotlin capture. */
#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include "wsprsim_utils.h"
int printdata = 0;
int main(int argc, char **argv) {
    if (argc != 3) return 1;
    double offset = atof(argv[2]);
    unsigned char symbols[162];
    char *h = calloc(32768, 13), *l = calloc(32768, 5);
    if (!h || !l || !get_wspr_channel_symbols("DD0UL JN58 37", h, l, symbols)) return 2;
    FILE *f = fopen(argv[1], "wb");
    if (!f) return 3;
    double phase = 0;
    unsigned rng = 1234567u;
    for (int i = 0; i < 90000; i++) {
        int sym = (i >= 750) ? (i-750)/512 : -1;
        double amp = (sym >= 0 && sym < 162) ? 0.6 : 0;
        if (amp) phase += 2*M_PI*(offset + (symbols[sym]-1.5)*375.0/256.0)/750.0;
        rng = rng*1664525u+1013904223u;
        float re = amp*cos(phase) + 0.02*((rng>>8)/8388608.0-1);
        rng = rng*1664525u+1013904223u;
        float im = amp*sin(phase) + 0.02*((rng>>8)/8388608.0-1);
        if (fwrite(&re, sizeof(float), 1, f)!=1 || fwrite(&im, sizeof(float), 1, f)!=1) return 4;
    }
    free(h); free(l);
    return fclose(f)!=0;
}
