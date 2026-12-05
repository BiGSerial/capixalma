#!/system/bin/sh
# Uso: measure.sh <binário> <args...>  — imprime a saída e o pico de RSS (VmHWM) do processo.
cd /data/local/tmp/capixalma-llm
"$@" > out.txt 2>&1 &
pid=$!
peak=0
while kill -0 $pid 2>/dev/null; do
  hwm=$(grep VmHWM /proc/$pid/status 2>/dev/null | awk '{print $2}')
  [ -n "$hwm" ] && [ "$hwm" -gt "$peak" ] && peak=$hwm
  sleep 0.2
done
grep -E "^\|" out.txt
echo "PEAK_RSS_KB=$peak"
