# Diagnostic Engine 3.1 — Windows installer (không Python)
Giải nén ZIP vào root mã nguồn Pro Files NextGen 2.9 (cùng app/ và gradlew).
Chạy đúp APPLY_DIAGNOSTIC_3_1.cmd, chờ PASS rồi build APK và cập nhật đè.
Dùng Windows PowerShell có sẵn trên Windows 10/11; không cài Python, không cần quyền admin. CMD dùng ExecutionPolicy Bypass chỉ cho tiến trình mới, không đổi chính sách hệ thống. Nếu báo STOP, không build, gửi lại thông báo.
Không cần tìm mục log trong cài đặt MIUI. Sau khi cài APK mới, mở Cài đặt của **Pro Files**, cuộn tới Nhật ký chẩn đoán (dưới Hàng đợi sao chép / Khôi phục), bật công tắc, thử xóa ảnh test, mở lại Cài đặt, tắt và xuất TXT. Ghi chú trường hợp nào hiện popup. Không đọc được log hệ thống MIUI và chưa fix cảnh báo.
Installer chỉ sửa các đoạn khớp nguồn đã biết; tự nâng trace 3.0 nếu nhận dạng được. Không sửa blur, manifest, khóa ký, algoritm xóa hay những UI khác. Giữ backup .diagnostic31-backup-windows ở máy phát triển, không commit lên GitHub. Không dùng cùng gói Python. Hoàn tác bằng REMOVE_DIAGNOSTIC_3_1.cmd nếu code chưa bị sửa sau khi cài; nếu báo STOP thì dừng.
Kiểm tra trước nếu cần:
  powershell.exe -NoProfile -ExecutionPolicy Bypass -File tools/apply_diagnostic31.ps1 -Check
Giới hạn: chưa có PowerShell thật trong môi trường Linux để chạy script này; các hunk biến đổi đã được kiểm tra mô phỏng và cho đầu ra byte tương đương bản Python 3.1 trên các snapshot đã biết. APK cũng chưa được biên dịch do mạng không tải Gradle. Không bỏ qua lỗi STOP.
