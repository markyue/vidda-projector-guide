#!/usr/bin/env bash
# Generate Midnight Sound, the bundled original illustration and 20 s loop.
# Requires C++17, FFmpeg with libx264 and ffprobe. No input files or downloads.
set -euo pipefail
cd "$(dirname "$0")/.."
out=home/src/main/assets
mkdir -p "$out"
exe="tools/make_ambient.tmp.$$"
cleanup() { if [[ -f "$exe" ]]; then unlink "$exe"; fi; }
trap cleanup EXIT
"${CXX:-c++}" -std=c++17 -O3 -ffast-math -pthread tools/make_ambient.cpp -o "$exe"
read_frames=(-nostdin -loglevel error -y -f rawvideo -pixel_format rgb24 -video_size 1920x1080 -framerate 24 -i pipe:0 -map_metadata -1 -an -sn -dn)
# Keep the shutter open over exactly one period. Do not duplicate the first frame at the seam.
"$exe" 0 1 | ffmpeg "${read_frames[@]}" -frames:v 1 -q:v 2 -pix_fmt yuvj444p -flags:v +bitexact -fflags +bitexact "$out/aerial-still.jpg"
"$exe" | ffmpeg "${read_frames[@]}" -vf 'scale=in_range=full:out_range=tv:out_color_matrix=bt709,format=yuv420p' \
  -colorspace bt709 -color_range tv -color_primaries bt709 -color_trc bt709 \
  -c:v libx264 -preset medium -profile:v high -level:v 4.0 -crf 17 -maxrate 1800k -bufsize 3200k \
  -g 120 -bf 2 -refs 3 -movflags +faststart -fflags +bitexact -metadata encoder= "$out/aerial-flight.mp4"
ffprobe -v error -show_entries stream=codec_name,width,height,pix_fmt,r_frame_rate,nb_frames,duration:format=size "$out/aerial-flight.mp4"
