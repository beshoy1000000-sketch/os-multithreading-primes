#include <stdio.h>
#include <stdlib.h>
#include <pthread.h>
#include <time.h>
#include <stdint.h>

#define N 10000000
int T;               /* 0 = sequential, >0 = number of threads */
long counts[64];     /* one slot per thread (no shared counter) */

int isPrime(int n) {
    if (n < 2) return 0;
    if (n % 2 == 0) return n == 2;
    for (int i = 3; i * i <= n; i += 2)
        if (n % i == 0) return 0;
    return 1;
}

void* work(void* arg) {
    int id = (int)(intptr_t)arg;
    long c = 0;
    for (int i = 3 + 2 * id; i <= N; i += 2 * T) c += isPrime(i);
    counts[id] = c;
    return NULL;
}

long run() {
    long total = 1;                 /* العدد 2 (الأولي الزوجي الوحيد) */
    if (T == 0) {                   /* sequential */
        for (int i = 3; i <= N; i += 2) total += isPrime(i);
        return total;
    }
    pthread_t th[64];
    for (int i = 0; i < T; i++)
        pthread_create(&th[i], NULL, work, (void*)(intptr_t)i);
    for (int i = 0; i < T; i++) {
        pthread_join(th[i], NULL);
        total += counts[i];
    }
    return total;
}

double now() {
    struct timespec t;
    clock_gettime(CLOCK_MONOTONIC, &t);
    return t.tv_sec + t.tv_nsec / 1e9;
}

int main(int argc, char** argv) {
    T = argc > 1 ? atoi(argv[1]) : 0;
    run();                          /* warm-up */
    double sum = 0; long r = 0;
    for (int k = 0; k < 5; k++) {
        double s = now();
        r = run();
        sum += now() - s;
    }
    printf("Threads=%d Primes=%ld AvgTime=%.3f s\n", T, r, sum / 5.0);
    return 0;
}