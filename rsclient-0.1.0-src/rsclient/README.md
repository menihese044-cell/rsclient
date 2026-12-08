# RS Client — Beta 0.1.0 (MC 1.21.11, Fabric, Java 21)

Mod client-side, fokus **FPS + visual**. Tekan **F9** buat buka menu.

## Cara dapetin .jar (pilih 1)

### A) Paling gampang — GitHub (nggak perlu install apa-apa)
1. Bikin repo baru di github.com, upload SEMUA isi folder ini (termasuk folder `.github`).
2. Tab **Actions** -> tunggu build selesai (±3-5 menit).
3. Klik run-nya -> **Artifacts** -> download `rsclient-jar` -> di dalamnya ada `rsclient-0.1.0.jar`.
4. Taruh jar di `.minecraft/mods` bareng **Fabric API** (0.141.1+1.21.11). Selesai.

### B) Build di PC sendiri
1. Install JDK 21 + Gradle 9.2.1 (atau IntelliJ, import folder ini).
2. Jalanin: `gradle build`
3. Jar ada di `build/libs/rsclient-0.1.0.jar`.

Kalau Gradle bilang versi "not found": ganti 3 baris versi di `gradle.properties`
sama yang terbaru dari https://fabricmc.net/develop

## Isi Beta 0.1.0
- F9 GUI: kategori, search, toggle, slider, Save / Reset All / Close, scroll mouse wheel
- Config auto-save: `.minecraft/config/rsclient.json`
- Visuals: Fullbright, Zoom (tahan C), Clean Particles
- HUD: FPS, CPS, Keystrokes, Ping, Coordinates, Direction, Inventory HUD (27 slot persis)
- FPS: Dynamic FPS (turun pas alt-tab), Low-End Preset
- Tanpa mixin = nggak ganggu Sodium/Iris. Breaking block animation vanilla tidak disentuh.

## Belum ada (sesuai roadmap)
Main Menu custom, Combat (Side Shield/Target HUD/Hit Indicator), Motion Blur, X-Ray,
Block Outline custom, Cosmetics, Companion, Performance Engine (dipasang SETELAH lu test awal).
