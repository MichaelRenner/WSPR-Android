/* Independent of the Android encoder: upstream wsprsim_utils generates symbols.
 * Generate a synthetic 750 Hz IQ slot with the same layout as the Kotlin capture.
 * Optional SNRs are nominal dB in a 2500 Hz reference bandwidth, not calibrated RF. */
#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <stdint.h>
#include "wsprsim_utils.h"
int printdata = 0;
static uint32_t rng = 1234567u;
static double uniform(void) {
    rng = rng * 1664525u + 1013904223u;
    return ((rng >> 8) + 0.5) / 16777216.0;
}
int main(int argc, char **argv) {
    if (argc != 3 && argc != 4 && argc != 6) return 1;
    double offset = atof(argv[2]);
    const int noisy = argc >= 4, dual = argc == 6;
    double snr = noisy ? atof(argv[3]) : 0;
    double offset2 = dual ? atof(argv[4]) : 0;
    double snr2 = dual ? atof(argv[5]) : 0;
    unsigned char symbols[162], symbols2[162];
    char *h = calloc(32768, 13), *l = calloc(32768, 5);
    if (!h || !l || !get_wspr_channel_symbols("DD0UL JN58 37", h, l, symbols)) return 2;
    if (dual && !get_wspr_channel_symbols("K1JT FN20 30", h, l, symbols2)) return 2;
    FILE *f = fopen(argv[1], "wb");
    if (!f) return 3;
    double phase = 0, phase2 = 0;
    const double amplitude = 0.6;
    /* Complex white noise spans 750 Hz. Each quadrature has half its power. */
    double sigma = noisy ? amplitude * sqrt(750.0 / 5000.0 * pow(10.0, -snr / 10.0)) : 0;
    double amplitude2 = dual ? amplitude * pow(10.0, (snr2 - snr) / 20.0) : 0;
    for (int i = 0; i < 90000; i++) {
        int sym = (i >= 750) ? (i-750)/512 : -1;
        double amp = (sym >= 0 && sym < 162) ? amplitude : 0;
        double real = 0, imag = 0;
        if (amp) {
            phase += 2*M_PI*(offset + (symbols[sym]-1.5)*375.0/256.0)/750.0;
            real = amp*cos(phase); imag = amp*sin(phase);
            if (dual) {
                phase2 += 2*M_PI*(offset2 + (symbols2[sym]-1.5)*375.0/256.0)/750.0;
                real += amplitude2*cos(phase2); imag += amplitude2*sin(phase2);
            }
        }
        if (noisy) {
            double radius = sigma * sqrt(-2.0 * log(uniform()));
            double angle = 2*M_PI*uniform();
            real += radius*cos(angle); imag += radius*sin(angle);
        } else {
            /* Preserve the original strong-signal fixture's noise sequence. */
            rng = rng*1664525u+1013904223u;
            real += 0.02*((rng>>8)/8388608.0-1);
            rng = rng*1664525u+1013904223u;
            imag += 0.02*((rng>>8)/8388608.0-1);
        }
        float re = real, im = imag;
        if (fwrite(&re, sizeof(float), 1, f)!=1 || fwrite(&im, sizeof(float), 1, f)!=1) return 4;
    }
    free(h); free(l);
    return fclose(f)!=0;
}
