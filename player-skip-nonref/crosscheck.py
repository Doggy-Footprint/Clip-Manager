import json
import subprocess
import sys
from pathlib import Path

tool, path, out_dir = sys.argv[1], Path(sys.argv[2]), Path(sys.argv[3])
probe = json.loads(subprocess.check_output([
    "ffprobe", "-v", "error", "-select_streams", "v:0", "-show_packets", "-show_streams", "-show_data",
    "-show_entries", "packet=pos,size:stream=codec_name,extradata", "-of", "json", str(path)]))
codec = probe["streams"][0]["codec_name"]
extra = bytearray()
for line in probe["streams"][0].get("extradata", "").strip().splitlines():
    extra.extend(bytes.fromhex(line.split(":", 1)[1][:40].replace(" ", "")))
extra_path = out_dir / (path.name + ".extradata")
extra_path.write_bytes(bytes(extra))
if path.suffix == ".ts":
    raw = out_dir / (path.name + ".es")
    subprocess.check_call(["ffmpeg", "-v", "error", "-y", "-i", str(path), "-map", "0:v:0", "-c", "copy",
                           "-f", "h264" if codec == "h264" else "hevc", str(raw)])
    packets = json.loads(subprocess.check_output([
        "ffprobe", "-v", "error", "-select_streams", "v:0", "-show_packets", "-show_entries", "packet=pos,size",
        "-of", "json", "-f", "h264" if codec == "h264" else "hevc", str(raw)]))["packets"]
    media = raw
else:
    packets = probe["packets"]
    media = path
listing = "".join(f"{p['pos']} {p['size']}\n" for p in packets)
print(subprocess.run([tool, str(media), str(extra_path), codec], input=listing, capture_output=True,
                     text=True).stdout.strip())
