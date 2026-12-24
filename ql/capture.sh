set -euo pipefail
mkdir -p inputs
for item in sp:532fda70fa28f5d2ce259ece778c723ba15ba7d8 sb:c23ca2e5b11af9bf4dccabb404fb0a1503ec2262 cl:98a66f882eb1349b049d3d16357dd55850a68567; do
 name=${item%%:*}; sha=${item#*:}; git fetch --depth=1 origin "$sha";mkdir -p "inputs/$name";git archive FETCH_HEAD | tar -x -C "inputs/$name"
done
