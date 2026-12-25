cd "$(dirname "$0")/.."
W=$PWD/firmware-dump/p0231d/extbin
bash paket/titel-mod/test/trockenlauf.sh $W > work/tl-navi-bash.txt 2>&1 &
for s in dash mksh; do
  PATH="$PWD/work/$s-shim:$PATH" sh -c ':' || { echo "$s fehlt"; continue; }
  [ $s = mksh ] && [ -z "$(PATH="$PWD/work/$s-shim:$PATH" sh -c 'echo $KSH_VERSION')" ] && { echo "mksh-Umleitung wirkt nicht"; continue; }
  PATH="$PWD/work/$s-shim:$PATH" bash paket/titel-mod/test/trockenlauf.sh $W > work/tl-navi-$s.txt 2>&1 &
done
wait; for s in bash dash mksh; do echo "$s $(grep -c ^OK work/tl-navi-$s.txt) OK, $(tail -n 1 work/tl-navi-$s.txt)"; done
