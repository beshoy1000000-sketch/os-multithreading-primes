@echo off
cd /d "%~dp0"
echo ===== C =====
for %%t in (0 2 4 8 12) do primes.exe %%t
echo ===== Java =====
for %%t in (0 2 4 8 12) do java Primes %%t