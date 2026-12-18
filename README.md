<div align="center">
  <img src="app/src/main/res/drawable/app_logo.png" alt="DG-LAB TH Community Logo" width="120" />
  <h1>DG-LAB TH Community (v1.0)</h1>
  <p><strong>แอป Android Native (Kotlin + Jetpack Compose) อิสระโดยชุมชนสำหรับควบคุม COYOTE 3.0 และอุปกรณ์เสริม</strong><br/>
  โหมดมืดดำสนิท OLED Black • สลับภาษา ไทย 🇹🇭 / English 🇺🇸 • ซิงก์เสียงจากมือถือ • หน้าต่างลอย • ตัวแก้คลื่นแตะลากบนกราฟ • บันทึกค่าอัตโนมัติ</p>

  <p>
    <a href="https://github.com/jeerasak-dit/DG-LAB-TH-Community/releases/latest">
      <img src="https://img.shields.io/badge/Download-APK%20v1.0-0d9488?style=for-the-badge&logo=android&logoColor=white" alt="Download APK v1.0" />
    </a>
    <a href="LICENSE">
      <img src="https://img.shields.io/badge/License-GPL%20v3.0-blue?style=for-the-badge" alt="GNU GPL v3.0" />
    </a>
    <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-1e293b?style=for-the-badge&logo=android&logoColor=2dd4bf" alt="Android 8.0+" />
    <img src="https://img.shields.io/badge/Offline-100%25%20No%20Internet-15803d?style=for-the-badge" alt="100% Offline" />
  </p>

  <p>
    <a href="#-ฟีเจอร์หลักในเวอร์ชัน-10">ฟีเจอร์หลัก</a> •
    <a href="#-ภาพตัวอย่างอินเทอร์เฟซทุกหน้า-ทุกเมนู">ภาพตัวอย่าง UI</a> •
    <a href="#-การดาวน์โหลดและติดตั้งไฟล์-apk">การติดตั้ง</a> •
    <a href="DISCLAIMER.md">ข้อจำกัดความรับผิด</a> •
    <a href="PRIVACY.md">ความเป็นส่วนตัว</a> •
    <a href="CREDITS.md">เครดิต</a> •
    <a href="THIRD_PARTY_NOTICES.md">ไลบรารีภายนอก</a>
  </p>
</div>

> **ประกาศสถานะโครงการ (Unofficial Community Project):**  
> แอปพลิเคชันนี้เป็นโครงการอิสระที่พัฒนาขึ้นสำหรับชุมชนผู้ใช้ COYOTE 3.0 แจกจ่ายฟรีโดยไม่มีค่าใช้จ่าย ไม่มีการขายหรือเก็บค่าสมาชิก โครงการนี้ไม่มีความเกี่ยวข้องหรือได้รับการรับรองอย่างเป็นทางการจากผู้ผลิต DG-LAB หรือผู้ผลิตอุปกรณ์ใด ๆ  
> ชื่อผลิตภัณฑ์และเครื่องหมายการค้าของบุคคลที่สามทั้งหมดเป็นกรรมสิทธิ์ของเจ้าของสิทธิ์แต่ละราย — ดูรายละเอียดเพิ่มเติมใน [DISCLAIMER.md](DISCLAIMER.md)

---

## ✨ ฟีเจอร์หลักในเวอร์ชัน 1.0

- **24 คลื่นพรีเซ็ตออกแบบใหม่สำหรับชุมชน (Clean-room Presets):** ชุดคลื่นเริ่มต้นทั้ง 24 แบบถูกออกแบบค่าและโครงสร้างขึ้นใหม่ทั้งหมด พร้อมชื่อภาษาไทยและภาษาอังกฤษเฉพาะของโครงการ และยังคงรองรับการนำเข้าไฟล์ `.pulse` และ `.json` ของผู้ใช้เองได้อย่างสมบูรณ์
- **โหมดมืดดำสนิท (OLED Black `#000000`) & โหมดสว่าง:** สลับธีม (`☀ / ☾`) และสลับภาษา **ไทย 🇹🇭 / English 🇺🇸** ได้ทันทีจากแถบด้านบน พร้อมปุ่ม **`■ หยุดฉุกเฉิน`** (`■ E-STOP`) เข้าถึงได้ตลอดเวลา
- **บันทึกค่าทั้งหมดอัตโนมัติ (Auto-Save Persistence):** จดจำคลังคลื่นที่สร้าง/แก้ไขเอง, ลำดับ A/B, ตั้งค่าช่อง A/B, กฎ Civet, Love Spouse, Opossum, PawPrint, กฎออฟไลน์ และค่าการเล่นลงเครื่องอัตโนมัติแบบ Atomic JSON
- **ซิงก์เสียงจากมือถือ (`AudioPlaybackCapture` — Android 10+):**
  - **โหมด Funscript:** ดักจับเสียงภายในระบบจากแอปวิดีโอ/เพลง เพื่อสั่งเล่นหรือพัก Funscript อัตโนมัติตามขีดตัดเสียงเงียบ
  - **โหมดเสียง:** รองรับทั้ง **ไฟล์เสียง** (`WAV / MP3 / FLAC / OGG / M4A`) และ **ซิงก์เสียงจากมือถือ** (ดักจับเสียงภายในระบบ ไม่บันทึกไมโครโฟน) พร้อมมิเตอร์สด 3 ย่าน เบส / กลาง / แหลม
- **หน้าต่างลอย (Floating Mini Controller):** ลอยทับแอปอื่น (`SYSTEM_ALERT_WINDOW`) ปรับระดับ `CH A / CH B`, `พัก / เล่นต่อ`, `เสียง / เงียบ` และ `■ หยุดฉุกเฉิน` พร้อมโหมดย่อเป็นฟองลอยและลากย้ายตำแหน่งอิสระ
- **ตัวแก้คลื่นแบบแตะลากบนกราฟ & กราฟสด 2 มุมมอง:** แตะลากจุดคลื่นขึ้น–ลง (0–100%) ได้โดยตรงพร้อมปุ่มส่งทดสอบคลื่น 2 วินาที และสลับดูกราฟ **`คลื่นสด`** กับ **`ระดับ & ความร้อน`**
- **ปลดล็อกค่าละเอียดครบทุกอุปกรณ์:**
  - **แท็บ A/B (+21 ค่า):** Heat Limit & `heatDelay`, Adaptive, Warmup/Cooldown, Auto Increase, Variation (`Classic / Rhythm` + เส้นโค้ง + คลื่นทับชั่วคราว) และ Timers
  - **Civet (+16 ค่า):** กราฟแรงดันสด `kPa` เส้นแดง–น้ำเงิน และกฎแรงดันขั้นสูงครบทุกพารามิเตอร์
  - **Love Spouse (+6 ค่า & AdvSet):** ส่ง BLE Broadcast ตรงจากมือถือด้วย Legacy Connectable+Scannable `AdvertisingSetParameters` (Android 8–15) อัปเดตแพ็กเก็ตสดแบบไม่ชนกัน แสดง `TX Hex` สด เลือก/กำหนด **Prefix (`42 7C / 42 7D / Custom Hex`) & Company ID** เพิ่ม/ลบรหัสรุ่นเองได้ และแผนที่ความแรง 3 ช่วง
  - **Opossum V1 & PawPrint V1.1 & กฎออฟไลน์:** สเกลพัลส์ A/B, เลือก Event + เงื่อนไขร่วม Civet และคำสั่งอัตโนมัติ (`เงียบ / เปลี่ยนคลื่น / STOP`)
- **อ่านชื่อ Bluetooth จริง 4 ชั้น & ทำงานออฟไลน์ 100%:** อ่านชื่ออุปกรณ์จาก `Alias / Name / Raw AD Bytes / Discovery / GATT 0x2A00` พร้อมระบบเชื่อม MAC ล่าสุด 1 แตะ และไม่ขอสิทธิ์อินเทอร์เน็ต (`INTERNET`) ดูรายละเอียดใน [PRIVACY.md](PRIVACY.md)

---

## 📱 ภาพตัวอย่างอินเทอร์เฟซทุกหน้า ทุกเมนู

### ชุดที่ 1: แท็บ “เล่น” — คลื่นพื้นฐาน • ลำดับ • Funscript
![แท็บเล่น คลื่นพื้นฐาน ลำดับ Funscript](docs/screenshots/01_play_core.png)

### ชุดที่ 2: แท็บ “เล่น” — โหมดเสียง • สมดุลพัลส์ (BF) • หน้าต่างลอย
![โหมดเสียง สมดุลพัลส์ หน้าต่างลอย](docs/screenshots/02_play_audio_bf_float.png)

### ชุดที่ 3: แท็บ “อุปกรณ์” — COYOTE 3.0 • Civet • Love Spouse
![แท็บอุปกรณ์ COYOTE Civet Love Spouse](docs/screenshots/03_devices_1.png)

### ชุดที่ 4: แท็บ “อุปกรณ์” — Opossum V1 • PawPrint V1.1 • กฎออฟไลน์
![แท็บอุปกรณ์ Opossum PawPrint กฎออฟไลน์](docs/screenshots/04_devices_2.png)

### ชุดที่ 5: แท็บ “A/B” (ครบ 5 หมวด) & แท็บ “คลื่น”
![แท็บตั้งค่า A/B และคลังคลื่น](docs/screenshots/05_ab_waves.png)

### ชุดที่ 6: ตัวแก้คลื่นแตะลากบนกราฟ • แท็บบันทึก • โหมดภาษาอังกฤษ / สว่าง
![ตัวแก้คลื่นแตะลาก แท็บบันทึก โหมดภาษาอังกฤษและสว่าง](docs/screenshots/06_drag_logs_en.png)

---

## 📥 การดาวน์โหลดและติดตั้งไฟล์ APK

1. ไปที่หน้า **[Releases ล่าสุด](https://github.com/jeerasak-dit/DG-LAB-TH-Community/releases/latest)** แล้วดาวน์โหลดไฟล์ `.apk` (`DG-LAB-TH-Community-v1.0*.apk`) ลงมือถือ Android *(รองรับ Android 8.0 ขึ้นไป; ฟีเจอร์ซิงก์เสียงจากมือถือรองรับ Android 10 ขึ้นไป)*
2. เปิดไฟล์ `.apk` และอนุญาต **ติดตั้งแอปจากแหล่งที่ไม่รู้จัก (Install unknown apps)**
3. หากขึ้นหน้าต่างแจ้งเตือนจาก Google Play Protect สำหรับไฟล์ที่ติดตั้งนอก Play Store ให้แตะ **รายละเอียดเพิ่มเติม (More details) → ติดตั้งต่อไป (Install anyway)**
4. เปิดแอปและอนุญาตสิทธิ์ตามฟีเจอร์ที่ใช้งาน (ดูคำอธิบายสิทธิ์ทั้งหมดใน [PRIVACY.md](PRIVACY.md))

---

## 🛠️ การคอมไพล์และออกเวอร์ชันอัตโนมัติด้วย GitHub Actions

โปรเจกต์มาพร้อมเวิร์กโฟลว์ `.github/workflows/build-apk.yml` (JDK 17 + Gradle 8.9 + AGP 8.7.2):

- **Push ปกติขึ้น Branch `main`:** ระบบจะคอมไพล์และอัปโหลด APK เป็น Artifact อัตโนมัติ
- **สร้าง GitHub Release พร้อมแนบ APK อัตโนมัติ:**
  1. ไปที่แท็บ **Actions → Build & Release DG-LAB TH Community APK → Run workflow** แล้วติ๊กถูกช่องสร้าง Release หรือ
  2. ติด Tag เวอร์ชันแล้ว Push เช่น `git tag v1.0 && git push origin v1.0`
- **การเซ็น Signed Release APK (แนะนำ):** เพิ่ม Repository Secrets 4 ตัวใน **Settings → Secrets and variables → Actions** ได้แก่ `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` ระบบจะสลับไปสร้าง Signed Release APK อัตโนมัติ

---

## 📚 เอกสารประกอบโครงการ (Project Documentation)

| เอกสาร | รายละเอียด |
| :--- | :--- |
| [LICENSE](LICENSE) | สัญญาอนุญาตซอร์สโค้ดหลัก (**GNU General Public License v3.0**) |
| [DISCLAIMER.md](DISCLAIMER.md) | สถานะโครงการอิสระ, เครื่องหมายการค้า, ความปลอดภัยด้านฮาร์ดแวร์ และข้อจำกัดความรับผิด |
| [PRIVACY.md](PRIVACY.md) | นโยบายความเป็นส่วนตัว, การทำงานแบบออฟไลน์ 100% และคำอธิบายสิทธิ์ระบบ Android ทุกข้อ |
| [CREDITS.md](CREDITS.md) | เครดิตและแหล่งอ้างอิงเอกสารโปรโตคอลและชุมชนโอเพนซอร์ส |
| [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) | รายชื่อไลบรารีและโปรโตคอลภายนอกพร้อมรายละเอียดสัญญาอนุญาต |

---

## 📄 สัญญาอนุญาต (License)

ซอร์สโค้ดของโครงการนี้เผยแพร่ภายใต้สัญญาอนุญาต **[GNU General Public License v3.0 (GPL-3.0)](LICENSE)**  
โปรแกรมนี้แจกจ่ายโดยหวังว่าจะเป็นประโยชน์ แต่ **ไม่มีการรับประกันใด ๆ (AS IS)** โปรดอ่าน [DISCLAIMER.md](DISCLAIMER.md) ก่อนใช้งานร่วมกับอุปกรณ์จริง
