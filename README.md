# Media Delete Compatibility 3.0 — Diagnostic Patch (NextGen 2.9)

Đây là bản thêm nhật ký để xác định nguyên nhân, không phải bản sửa cảnh báo. Không thay đổi phương thức xóa hiện tại. Mã nguồn sản phẩm chưa được ghi đè.

## Áp dụng
1. Backup/commit source hiện tại; giải nén ZIP vào thư mục root dự án.
2. Windows PowerShell: chạy `python tools/apply_media_delete_trace.py --check`, sau đó `python tools/apply_media_delete_trace.py`. Nếu báo No change written thì dừng, không sửa thủ công.
3. Build APK như trước, dùng cùng khóa ký, cập nhật đè. Không gỡ app vì có thể mất Thùng rác nội bộ.
4. Chuẩn bị hai ảnh test khác nhau trong DCIM/Camera và DCIM/Screenshots, thêm ảnh tại Pictures. Dùng Android SDK Platform Tools (adb), kết nối USB debugging với máy tính của bạn. Chỉ bật khi cần và tắt sau khi kiểm thử.
5. Trên máy tính chạy:
   ```
   adb devices
   adb logcat -v threadtime -s PROFilesDeleteTrace:I "*:S"
   ```
   Sau đó xóa ảnh test từ Pro Files, từng thao tác riêng, ghi lại popup hiện hay không; Ctrl+C để dừng. Nếu tag không có dòng, kiểm tra APK đã build trace và media được capture. Không xóa log hệ thống.
6. Đối chiếu trạng thái AppOps (chỉ đọc):
   ```
   adb shell cmd appops get com.aistudio.tepsach.vqmrkx MANAGE_EXTERNAL_STORAGE
   adb shell cmd appops get com.ace.ex.file.manager MANAGE_EXTERNAL_STORAGE
   adb shell getprop ro.build.version.sdk
   adb shell getprop ro.miui.ui.version.name
   ```
   Cần APK cũ và mới, dùng Android SDK build-tools:
   ```
   apksigner verify --print-certs old.apk
   apksigner verify --print-certs new.apk
   ```
   So sánh SHA-256 certificate digest (không gửi private key/keystore). Gửi lại kết quả trace và mô tả thời điểm popup, phiên bản MIUI; rà soát và bỏ thông tin cá nhân trước khi chia sẻ.
7. Khi xong: `python tools/apply_media_delete_trace.py --remove`, build lại bản chính thức, tắt USB debugging nếu không dùng.

Chi tiết đối chiếu và giới hạn: DEVLOG/NEXTGEN29_MEDIA_DELETE_ENGINE_3_0_AUDIT_VI.md.
