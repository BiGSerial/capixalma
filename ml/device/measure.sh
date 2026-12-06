#!/system/bin/sh
# Uso: measure.sh <binário> <args...>
# Imprime a tabela do benchmark, os buffers do llama.cpp e os picos de memória do processo:
# VmHWM (RSS total), RssAnon (memória própria, não descartável) e RssFile (páginas de arquivo,
# como pesos via mmap e o próprio binário, que o kernel pode descartar e reler).
cd /data/local/tmp/capixalma-llm
"$@" > out.txt 2>&1 &
pid=$!
hwm=0; anon=0; file=0
while kill -0 $pid 2>/dev/null; do
  st=$(cat /proc/$pid/status 2>/dev/null)
  h=$(echo "$st" | awk '/VmHWM/{print $2}'); a=$(echo "$st" | awk '/RssAnon/{print $2}'); f=$(echo "$st" | awk '/RssFile/{print $2}')
  [ -n "$h" ] && [ "$h" -gt "$hwm" ] && hwm=$h
  [ -n "$a" ] && [ "$a" -gt "$anon" ] && anon=$a
  [ -n "$f" ] && [ "$f" -gt "$file" ] && file=$f
  sleep 0.1
done
grep -E "^\|" out.txt
grep -E "buffer size" out.txt | sed 's/^.*: *//' | sort | uniq
echo "PEAK_RSS_KB=$hwm PEAK_ANON_KB=$anon PEAK_FILE_KB=$file"
