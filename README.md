# Pro Files NextGen 2.9 — Media Delete Diagnostic Engine 3.1

Ghi log trực tiếp trong app, không cần ADB. Không phải bản sửa cảnh báo MIUI, không đổi thuật toán xóa.

## Áp dụng (Windows)
1. Backup hoặc commit source NextGen 2.9. Giải nén toàn bộ ZIP vào root dự án (cùng thư mục app/ và gradlew).
2. Chạy đúp **APPLY_DIAGNOSTIC_3_1.cmd** (cần Python 3). Hoặc mở CMD tại root, chạy:
   ```cmd
   python tools/apply_diagnostic31.py --check
   python tools/apply_diagnostic31.py
   ```
   Nếu báo STOP, dừng lại và gửi thông báo lỗi; script không ghi đè nguồn không nhận dạng được.
3. Chỉ build sau dòng PASS. Build APK như trước, ký bằng khóa cũ, cập nhật đè; không gỡ app vì có thể mất dữ liệu riêng và Thùng rác.

Không cần áp dụng Diagnostic 3.0 trước. Script tự thay các marker 3.0 đã nhận dạng; tương thích bản rollback và notifyRemoval. Nếu đã dùng patch Transparency 2 / Blur 10 thì giữ nguyên. Không cần dùng lại patch Notice. Không ghi đè UI bất kỳ ngoài chèn mục mới vào Cài đặt.
Giữ .diagnostic31-backup ở máy phát triển, không đưa lên GitHub. Không xóa backup trước khi xác nhận ổn định.

## Lấy log trên điện thoại
1. Mở **Cài đặt → Nhật ký chẩn đoán**, bên dưới nút Hàng đợi sao chép / Khôi phục.
2. Nếu có log cũ thì chọn **Xóa nhật ký**; bật công tắc ghi nhật ký và đóng Cài đặt.
3. Dùng ảnh test (không dùng ảnh thật). Thử riêng chuyển vào Thùng rác và xóa vĩnh viễn từ DCIM/Camera, DCIM/Screenshots, Pictures. Ghi lại trường hợp nào hiện cảnh báo MIUI; lưu ý timestamp gần đúng nếu có.
4. Mở Cài đặt, tắt ghi nhật ký, chọn **Xuất nhật ký TXT**; chọn Downloads hoặc vị trí bạn muốn trong trình chọn tệp hệ thống. Gửi tệp ProFiles_Diagnostic_3.1.txt cùng mô tả thao tác.
5. Có thể xóa nhật ký trong app khi xong. Tắt ghi log không xóa nhật ký đã có, và mỗi tiến trình mới mặc định tắt.

Log chỉ ghi các mốc của hai luồng xóa, không đọc log bảo mật hệ thống MIUI, không biết chính xác thời điểm ROM hiển thị cảnh báo. SCAN_SUBMITTED chỉ là lời gọi scanner đã trả về; không chứng minh scanner hoàn thành.

## Hoàn tác
```cmd
python tools/apply_diagnostic31.py --remove --check
python tools/apply_diagnostic31.py --remove
```
Chỉ phục hồi byte nguồn cũ nếu các tệp sau khi áp patch chưa sửa; nếu đã chỉnh tiếp, script từ chối để không đè công việc mới. Hoàn tác nguồn không tự xóa dữ liệu log trên điện thoại; dùng nút Xóa nhật ký trước nếu muốn.

Chi tiết và giới hạn: DEVLOG/NEXTGEN29_DIAGNOSTIC_ENGINE_3_1_VI.md.
