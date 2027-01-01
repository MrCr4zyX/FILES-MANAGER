# Pro Files NextGen 2.9 — File Operations Engine 5.0 (Preview)
## Áp dụng Windows (không Python, không PowerShell)
1. Sao lưu mã nguồn đang dùng, đặc biệt app/src. Không xóa dữ liệu app.
2. Giải nén ZIP, sao chép thư mục app và DEVLOG vào thư mục gốc dự án (nơi có settings.gradle.kts), chọn Replace existing files. Patch được tạo trên FILES-MANAGER(1).zip và đã gộp các thay đổi 4.0 Direct. Không cần áp dụng 4.0 trước. Không chép đè bất kỳ patch xóa cũ nào sau 5.0.
3. Build APK như thường lệ; chưa xác nhận build thành công ở môi trường này.
4. Giữ mặc định tắt “Tăng tốc chuyển vào Thùng rác (thử nghiệm)” trong nhóm cài đặt chẩn đoán xóa. Chỉ bật trên tệp thử nghiệm, có bản sao dự phòng. Test xóa, Undo, thùng rác và khôi phục trên bộ nhớ chính/thẻ SD.
5. Trước khi hạ phiên bản, tắt tối ưu và khôi phục toàn bộ mục thùng rác đã chuyển theo cơ chế 5.0. Bản cũ không đọc thùng rác trên vùng lưu trữ ngoài. Không gỡ app/xóa dữ liệu app khi còn file trong thùng rác.
## Cơ chế
Raw File API là luồng xóa duy nhất; không có ba chế độ xóa thử nghiệm. Thùng rác mặc định vẫn dùng thư mục riêng-internal hiện có. Tùy chọn thử nghiệm chỉ đổi vị trí lưu khi cùng thiết bị lưu trữ và hệ thống hỗ trợ atomic move. Không có cam kết hết cảnh báo MIUI.
