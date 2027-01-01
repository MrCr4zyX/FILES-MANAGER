# Pro Files NextGen 2.9 — Delete Manager 4.0 Direct Patch

Ngày 01/01/2027. Tích hợp trực tiếp trên ZIP FILES-MANAGER(1).zip do người dùng gửi (sau Diagnostic 3.1 và 3.2 Preview). Chỉ chứa 5 file Kotlin thay đổi và 1 file test mới, không chứa project .git, credentials, cấu hình signing, script cài đặt và backup cũ.

## Cài đặt

Sao lưu project hoặc commit Git trước. Giải nén vào đúng thư mục gốc dự án chứa app/ và gradlew.bat; chọn ghi đè. Không chạy CHECK/APPLY của bản 4.0 cũ nữa, không cần Python/PowerShell. Build APK bằng workflow hiện có. Cài đè APK, không gỡ ứng dụng nếu muốn giữ dữ liệu và thùng rác. Không dùng các bản patch 4.0/R2 cũ sau bản này.

## Khác biệt mã nguồn thực tế

FileRepository.kt của người dùng đang dùng MediaMutationSync.notify(context, oldMedia, diagnosticTrace) (nhánh rollback), và thiếu hai hậu điều kiện: xác nhận đích trash tồn tại và nguồn không còn, và xác nhận file đã mất sau deleteRecursively. Hai điều kiện an toàn này được bổ sung lại nguyên dạng như thiết kế 4.0 trước đó, không thay đổi phương thức thực thi rename/copy/delete hoặc gọi MediaScanner. Tất cả phần ngoài cụm xóa/khôi phục giữ nguyên.

## Nâng cấp

- Bộ đệm SHA-256/so sánh được tái sử dụng theo lô; vẫn giữ fsync, hash, đối chiếu cây/byte trước xóa nguồn. 
- Truy vấn SQLite theo phạm vi path có chỉ mục thay cho quét toàn bảng; giảm ghi trạng thái incomplete lặp; không đổi schema, version.
- Loại yêu cầu xóa trùng đường dẫn, giảm cache invalidation trùng, chặn xóa thư mục gốc, báo dọn trash không thành công nếu còn file hoặc không đọc được.
- Giữ độ sâu danh sách khi viewer xóa ảnh, Undo và khôi phục.
- Giữ vị trí thùng rác private, journal, khóa mutation, Undo, Diagnostic, UI và nhánh MediaStore/SAF/Raw API test riêng của 3.2. Không đổi mặc định xóa; tùy chọn test 3.2 vẫn như hiện tại. Không thay đổi quyền ứng dụng, SDK, signing, blur/alpha, xác nhận dọn thùng rác.

## Kiểm thử

Đã đối chiếu toàn bộ app/src với bản nhập, chỉ thay đổi 5 file và thêm 1 test. Kiểm tra tĩnh thứ tự journal/copy/verify/delete/Undo/notify; giữ nguyên hai lời gọi MediaMutationSync.notify. Kết quả SQLite thực thi truy vấn thật: 200 lượt xóa/60.000 bản ghi trên bộ nhớ cục bộ, ~1,641 s cũ và ~0,0021 s mới; chỉ là microbenchmark SQL trên máy phát triển, không phải tốc độ xóa Android. Xem tệp kết quả đi kèm.

Đã thử lệnh Gradle testDebugUnitTest cho DeleteManager40Test nhưng Gradle wrapper 9.3.1 tải không được do network unreachable. Chưa biên dịch APK, 7 ca Robolectric/JUnit chưa chạy; chưa kiểm thử thiết bị MIUI Android 11. Bản này tối ưu tốc độ và an toàn nhưng không cam kết hết thông báo bảo vệ ảnh. Test với bản sao ảnh/video không quan trọng, kiểm tra xóa + Undo và thùng rác trước khi dùng dữ liệu thật.
