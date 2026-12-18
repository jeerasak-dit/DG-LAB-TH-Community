# Privacy Policy (นโยบายความเป็นส่วนตัวและการใช้สิทธิ์ระบบ)

**อัปเดตล่าสุด:** เวอร์ชัน `1.0`  
**แอปพลิเคชัน:** `DG-LAB TH Community` (`com.dglab.android`)

---

## 1. หลักการสำคัญ: ทำงานออฟไลน์ 100% (100% Offline-First)

- แอปพลิเคชันนี้ **ไม่ขอสิทธิ์เชื่อมต่ออินเทอร์เน็ต (`android.permission.INTERNET`)** ในไฟล์ `AndroidManifest.xml`
- **ไม่มีการเก็บข้อมูลส่วนบุคคล (No Personal Data Collection)** ไม่มีระบบบัญชีผู้ใช้ ไม่มีการติดตามพฤติกรรม (Analytics / Telemetry) ไม่มีระบบส่งรายงานข้อผิดพลาดอัตโนมัติ และไม่มีโฆษณา
- ข้อมูลทั้งหมดที่เกิดขึ้นจากการใช้งาน (เช่น การตั้งค่า ชื่อ/MAC ของอุปกรณ์ หรือการประมวลผลเสียงแบบเรียลไทม์) **อยู่ภายในเครื่องมือถือของผู้ใช้เท่านั้น** และไม่ถูกส่งออกไปยังเซิร์ฟเวอร์ใด ๆ

---

## 2. คำอธิบายสิทธิ์ระบบ Android ที่แอปขอใช้งาน

แอปขอเฉพาะสิทธิ์ที่จำเป็นต่อการสื่อสารกับอุปกรณ์ Bluetooth และฟีเจอร์ควบคุมในเครื่อง ดังนี้:

| สิทธิ์ใน `AndroidManifest.xml` | วัตถุประสงค์ในการใช้งาน | การจัดเก็บ / ส่งต่อข้อมูล |
| :--- | :--- | :--- |
| `BLUETOOTH`, `BLUETOOTH_ADMIN`, `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`, `BLUETOOTH_ADVERTISE` | ค้นหา เชื่อมต่อ อ่านค่าแบตเตอรี่/แรงดัน และส่งคำสั่ง BLE ไปยัง COYOTE 3.0, Civet, Love Spouse, Opossum และ PawPrint | เก็บเฉพาะ MAC Address และชื่ออุปกรณ์ล่าสุดไว้ในเครื่องเพื่อปุ่มเชื่อมด่วน 1 แตะ |
| `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` | จำเป็นสำหรับระบบปฏิบัติการ Android บางรุ่น/บางยี่ห้อเพื่อให้สแกนหาอุปกรณ์ BLE รอบข้างได้ | **แอปไม่อ่าน ไม่บันทึก และไม่นำพิกัด GPS ไปใช้ใด ๆ ทั้งสิ้น** |
| `RECORD_AUDIO` + `FOREGROUND_SERVICE_MEDIA_PROJECTION` | ใช้ร่วมกับ Android `AudioPlaybackCapture` API (Android 10+) เพื่อดักจับ **เสียงภายในระบบมือถือ** สำหรับฟีเจอร์ **ซิงก์เสียงจากมือถือ** ในโหมด Funscript และโหมดเสียง *(ไม่เปิดไมโครโฟนเพื่อบันทึกเสียงพูด)* | ประมวลผลระดับความดังและย่านเสียงแบบเรียลไทม์ในหน่วยความจำชั่วคราว (RAM) เท่านั้น **ไม่บันทึกเป็นไฟล์เสียงและไม่ส่งออกนอกเครื่อง** |
| `SYSTEM_ALERT_WINDOW` | แสดง **หน้าต่างลอย (Floating Mini Controller)** ทับแอปอื่นเพื่อให้ปรับความแรง A/B และกดหยุดฉุกเฉินได้ทันที | ไม่เก็บข้อมูลหน้าจอหรือเนื้อหาจากแอปอื่น |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE`, `POST_NOTIFICATIONS`, `WAKE_LOCK` | คงการเชื่อมต่อ BLE และปุ่ม **■ หยุดฉุกเฉิน** บนแถบแจ้งเตือนขณะทำงานเบื้องหลังหรือขณะหน้าจอดับ | ใช้แสดงสถานะการทำงานบนเครื่องเท่านั้น |

---

## 3. ข้อมูลที่บันทึกไว้ในเครื่อง (Local Storage)

แอปบันทึกเฉพาะการตั้งค่าการใช้งานของผู้ใช้ไว้ในพื้นที่ส่วนตัวของแอป (App-private storage) บนมือถือเครื่องนั้นเท่านั้น ได้แก่:
- **`dglab_autosave_v24.json`:** คลังคลื่นที่ผู้ใช้สร้าง/แก้ไขเอง, ลำดับ A/B, ค่าตั้งค่าช่อง A/B, ค่าอุปกรณ์เสริม (Civet, Love Spouse, Opossum, PawPrint), กฎออฟไลน์ และค่าการเล่นล่าสุด
- **`SharedPreferences` (`dglab_prefs`):** โหมดมืด/สว่าง, ภาษาที่เลือก (`TH/EN`), MAC Address และชื่อเครื่องล่าสุดของอุปกรณ์แต่ละตัว, และรหัสรุ่น Love Spouse ที่ผู้ใช้เพิ่มเอง
- **ไฟล์นำเข้า/ส่งออก (JSON / `.pulse` / `.funscript` / ไฟล์เสียง):** แอปเข้าถึงเฉพาะไฟล์ที่ผู้ใช้เลือกเองผ่านตัวเลือกไฟล์ของระบบ Android (Storage Access Framework) เท่านั้น

### การลบข้อมูลทั้งหมด
ผู้ใช้สามารถลบข้อมูลที่แอปบันทึกไว้ทั้งหมดได้ทุกเมื่อโดยไปที่ **การตั้งค่ามือถือ (Settings) → แอป (Apps) → DG-LAB TH Community → ที่เก็บข้อมูล (Storage) → ล้างข้อมูล (Clear storage/data)** หรือถอนการติดตั้งแอป

---

## 4. ลิงก์ภายนอกและการเชื่อมต่อเครือข่าย (External Links & Network)

แอปพลิเคชันนี้ไม่มีลิงก์เชื่อมโยงออกไปยังเว็บไซต์ภายนอกภายในตัวแอป และทำงานแบบออฟไลน์ภายในเครื่องทั้งหมด 100%

---

### English Summary
**DG-LAB TH Community** operates **100% offline** and does **not** declare the `INTERNET` permission. No personal data, analytics, audio recordings, or location coordinates are collected or transmitted. Permissions (`Bluetooth`, `Location` for OEM BLE discovery, `RECORD_AUDIO` + `MediaProjection` for internal system audio sync via `AudioPlaybackCapture`, and `SYSTEM_ALERT_WINDOW` for the Floating Mini Controller) are used strictly on-device. All user settings are stored locally and can be cleared anytime via Android App Settings.
