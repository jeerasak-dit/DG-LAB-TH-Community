# Third-Party Notices & Open-Source Licenses

เอกสารนี้ระบุรายชื่อไลบรารีโอเพนซอร์ส เครื่องมือพัฒนา และเอกสารโปรโตคอลภายนอกที่นำมาใช้หรืออ้างอิงในแอปพลิเคชัน **DG-LAB TH Community (Android)**

---

## 1. Android & Kotlin Libraries (Bundled / Compiled Dependencies)

ไลบรารีทั้งหมดที่ประกาศใน `app/build.gradle.kts` และ `build.gradle.kts` เผยแพร่ภายใต้สัญญาอนุญาต **Apache License 2.0** ซึ่งเข้ากันได้กับสัญญาอนุญาตหลักของโครงการ (**GNU GPL v3.0**):

| ไลบรารี / เครื่องมือ | เวอร์ชันที่ใช้ | ผู้พัฒนา | สัญญาอนุญาต |
| :--- | :--- | :--- | :--- |
| **AndroidX Core KTX** (`androidx.core:core-ktx`) | `1.13.1` | Google / The Android Open Source Project | Apache License 2.0 |
| **AndroidX Lifecycle Runtime KTX** (`androidx.lifecycle:lifecycle-runtime-ktx`) | `2.8.7` | Google / AOSP | Apache License 2.0 |
| **AndroidX Lifecycle ViewModel Compose** (`androidx.lifecycle:lifecycle-viewmodel-compose`) | `2.8.7` | Google / AOSP | Apache License 2.0 |
| **AndroidX Activity Compose** (`androidx.activity:activity-compose`) | `1.9.3` | Google / AOSP | Apache License 2.0 |
| **Jetpack Compose BOM** (`androidx.compose:compose-bom`) (`ui`, `ui-graphics`, `ui-tooling`, `ui-tooling-preview`, `material3`, `material-icons-extended`) | `2024.10.01` | Google / AOSP | Apache License 2.0 |
| **Kotlin / Kotlin Compose Compiler Plugin** (`org.jetbrains.kotlin.*`) | `2.0.21` | JetBrains s.r.o. | Apache License 2.0 |
| **Kotlinx Coroutines Android** (`org.jetbrains.kotlinx:kotlinx-coroutines-android`) | `1.9.0` | JetBrains s.r.o. | Apache License 2.0 |
| **Android Gradle Plugin (AGP)** (`com.android.application`) | `8.7.2` | Google / AOSP | Apache License 2.0 |
| **Gradle Build Tool** | `8.9` | Gradle Inc. | Apache License 2.0 |

> *ข้อความเต็มของ Apache License 2.0 สามารถดูได้ที่:* <https://www.apache.org/licenses/LICENSE-2.0>

---

## 2. Protocol Specifications & Community Format References

ซอร์สโค้ดในโฟลเดอร์ `ble/` และ `core/` ของแอปพลิเคชันนี้เขียนขึ้นใหม่ด้วยภาษา Kotlin โดยอ้างอิงข้อกำหนดทางเทคนิคเพื่อความเข้ากันได้กับฮาร์ดแวร์ (Hardware Interoperability) จากแหล่งข้อมูลต่อไปนี้:

### 2.1 DG-LAB Official Bluetooth Protocol
- **แหล่งอ้างอิง:** [dungeonlab-open/dglab-bluetooth-protocol](https://github.com/dungeonlab-open/dglab-bluetooth-protocol)
- **ขอบเขตที่ใช้:** ข้อมูล GATT Service/Characteristic UUID (`180C`, `150A`, `150B`, `1500`), โครงสร้างคำสั่งแพ็กเก็ต (`0xB0`, `0xBF`, `0xB1`) และโครงสร้างการสื่อสาร BLE สำหรับอุปกรณ์ COYOTE 3.0 และอุปกรณ์เสริมในตระกูลเดียวกัน รวมถึงรูปแบบตัวอ่านไฟล์ `.pulse` ที่ผู้ใช้นำเข้าเอง
- **หมายเหตุเงื่อนไข:** เอกสารต้นทางระบุว่าการใช้งานเชิงพาณิชย์ต้องได้รับอนุญาตจากผู้ผลิตก่อน โครงการนี้พัฒนาและแจกจ่ายฟรีเพื่อการใช้งานส่วนตัวและชุมชนโดยไม่มีวัตถุประสงค์เชิงพาณิชย์

### 2.2 Funscript Format & Motion-to-Pulse Concepts (Funscript / Howl Reference)
- **แหล่งอ้างอิง:** รูปแบบไฟล์ JSON มาตรฐานเปิดของชุมชน `.funscript` (คีย์ `actions` กับ `at`/`pos` และแกนเสริม T-Code `L0–L2`, `R0–R2`) และแนวคิดการแปลงการเคลื่อนไหวเป็นพัลส์ในชุมชน (เช่น แนวคิดจากเครื่องมือชุมชนอย่าง Howl ภายใต้ MIT License)
- **ขอบเขตที่ใช้:** ไฟล์ `core/FunscriptEngine.kt` ถูกเขียนขึ้นใหม่ทั้งหมดด้วยภาษา Kotlin โดยใช้คณิตศาสตร์มาตรฐาน (Linear/Cubic Hermite Interpolation, Gaussian smoothing และ Soft-clipping) ไม่ได้นำซอร์สโค้ดต้นฉบับภายนอกมารวมโดยตรง

### 2.3 Love Spouse BLE Advertising Protocol (MuSe-Protocol Reference)
- **แหล่งอ้างอิง:** ข้อมูลแพ็กเก็ต BLE Advertising (Manufacturer ID `0xFFF0`) ที่เผยแพร่และจัดทำเอกสารโดยชุมชนโอเพนซอร์ส (เช่น กลุ่มเอกสาร MuSe-Protocol / Buttplug / ชุมชนนักพัฒนา BLE)
- **ขอบเขตที่ใช้:** ไฟล์ `ble/LoveSpouseAdvertiser.kt` เขียนขึ้นใหม่ด้วย Android `BluetoothLeAdvertiser` / `AdvertisingSetParameters` API (Legacy Connectable+Scannable พร้อม Fallback) เพื่อส่งสัญญาณ BLE Broadcast ควบคุมรูปแบบการสั่นพื้นฐาน (รูปแบบ 1–9 และ STOP) พร้อมรองรับการเลือกหรือกำหนด Prefix สำหรับอุปกรณ์ที่ผู้ใช้เป็นเจ้าของเอง

---

## 3. Built-in Waveforms & Assets

- **ชุดพรีเซ็ตคลื่นเริ่มต้น 24 แบบ (`core/AndroidWave.kt`):** ในเวอร์ชัน `1.0` เป็นต้นไป ชุดพรีเซ็ตเริ่มต้นทั้งหมดถูกออกแบบโครงสร้างจุดคลื่น คาบเวลา และชื่อภาษาอังกฤษขึ้นใหม่ทั้งหมดเพื่อใช้ในโครงการชุมชนนี้โดยเฉพาะ ไม่ได้นำชุดข้อมูลพรีเซ็ตจาก APK ทางการของผู้ผลิตมาบรรจุไว้
- **โลโก้และไอคอนแอป (`app_logo.png`, `ic_launcher*`):** ออกแบบขึ้นใหม่เฉพาะสำหรับโครงการ **DG-LAB TH Community**

---

## 4. License Compatibility Notice

โครงการนี้เผยแพร่ซอร์สโค้ดหลักภายใต้ **GNU General Public License v3.0 (GPL-3.0)** ซึ่งเข้ากันได้กับไลบรารีภายใต้ **Apache License 2.0** และแนวคิด/ข้อมูลอ้างอิงภายใต้ **MIT License** หากเจ้าของสิทธิ์รายใดพบข้อมูลที่ต้องการให้เพิ่มเครดิต แก้ไข หรือถอดถอน โปรดแจ้งผ่านหน้า [GitHub Issues](https://github.com/jeerasak-dit/DG-LAB-TH-Community/issues)
