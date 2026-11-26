#!/bin/bash
# A contact sheet of screenshots, 4 to a row at 60%: sheet.sh out.png img1.png img2.png ...
out="$1"; shift
args=(); n=0
for f in "$@"; do args+=(-i "$f"); n=$((n+1)); done
cols=4; rows=$(( (n + cols - 1) / cols ))
filter=""; idx=0
for ((r=0; r<rows; r++)); do
  row=""; c=0
  for ((k=0; k<cols; k++)); do
    if [ $idx -lt $n ]; then filter+="[$idx]scale=288:480[s$idx];"; row+="[s$idx]"; idx=$((idx+1)); c=$((c+1));
    else filter+="color=white:288x480[p${r}_$k];"; row+="[p${r}_$k]"; c=$((c+1)); fi
  done
  filter+="${row}hstack=inputs=$cols[r$r];"
done
vs=""; for ((r=0; r<rows; r++)); do vs+="[r$r]"; done
if [ $rows -gt 1 ]; then filter+="${vs}vstack=inputs=$rows[out]"; else filter+="[r0]copy[out]"; fi
ffmpeg -loglevel error -y "${args[@]}" -filter_complex "$filter" -map "[out]" -frames:v 1 "$out"
