# Drako 3D (Blender)

Model dan animasi maskot Drako dibuat lewat skrip Blender (modul Python `bpy`, render Cycles CPU).

```bash
python3 -m venv bpyenv && bpyenv/bin/pip install bpy==5.3.1
bpyenv/bin/python tools/drako_blender/render_all.py
```

Hasil: urutan PNG 512x512 transparan per animasi (idle, cheer, sleep, fly, shy, wake) di `out/`.
Aplikasi memakai versi WebP yang sudah dipotong di `app/src/main/assets/drako/<animasi>/` beserta `crop.json`.
Atur folder kerja dengan variabel `DRAKO_OUT` (bawaan: folder skrip ini).
