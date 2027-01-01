# File Operations Engine 5.0 — 01/01/2027
## Phạm vi
- Nền: FILES-MANAGER(1).zip + Delete Manager 4.0 Direct. Giữ đường xóa file gốc; bỏ lựa chọn xóa thử nghiệm MediaStore/SAF, không bỏ API phục vụ chức năng khác. Không đổi quyền, package/signing, blur, giao diện ngoài cài đặt xóa.
- Một luồng chuyển thùng rác hoặc xóa vĩnh viễn theo lựa chọn thông thường. Legacy rename/copy xác minh SHA-256 và đồng bộ giữ nguyên.
- Tùy chọn thử nghiệm mặc định tắt: Android 11+, file thường, cùng st_dev, ngoài personal/private, thử ATOMIC_MOVE vào slot UUID tại external app-specific files. Journal trước di chuyển; kiểm tra hậu điều kiện; nếu không chắc chắn, giữ dữ liệu/journal và không fallback mù. Fallback legacy chỉ khi nguồn còn và đích chưa có, vùng còn mounted. Khôi phục ngoài dùng copy xác minh, không ghi đè. Tắt tùy chọn vẫn đọc mục cũ. Không xóa journal nếu vùng mất kết nối/không xác minh. Dọn toàn bộ bị chặn nếu có record ngoài chưa giải quyết.
- Mutex dùng chung trong tiến trình giữa các thao tác repository vốn có khóa và copy recovery/service; UI chặn xóa khi đang truyền, chặn truyền khi xóa/restore. Không phải khóa toàn bộ mọi tác vụ (FTP/SAF/cloud/app khác).
- Tải lại tab liên quan, giữ số item đã hiển thị, cập nhật index SQL theo prefix segment. Không tái thiết giao diện.
- Giữ Diagnostic Engine và thông báo MediaMutationSync, không tìm cách bỏ qua bảo vệ của MIUI. Prism cũng cảnh báo theo người dùng; chưa chứng minh lỗi ROM cụ thể.
## Kiểm thử
- PASS so sánh tệp và kiểm tra tĩnh các invariant ghi journal, mặc định tắt, đồng bộ media, kiểm tra vùng, đóng gói.
- PASS kiểm thử SQLite trên host về xóa subtree, ký tự wildcard/Unicode, đánh dấu incomplete và truy vấn index. Không phải benchmark trên điện thoại.
- Bổ sung FileOperations50Test và giữ DeleteManager40Test (Robolectric): preference, UUID slot, atomic move/collision, refresh boundary, record không truy cập, sao chép xác minh. Chưa chạy được test Kotlin: Gradle wrapper không tải được Gradle 9.3.1 do Network is unreachable. Chưa build APK, chưa kiểm thử MIUI Android 11, chưa xác nhận độ mượt hay hiệu năng.
## Rủi ro / chưa triển khai
- Tối ưu volume là preview opt-in, chỉ file thường, không thư mục. ROM/FUSE có thể không hỗ trợ atomic move hoặc khác identity sau khi remount; record chưa xác minh có thể cần xử lý thủ công, dọn toàn bộ bị chặn để tránh mất dữ liệu. Không bảo đảm an toàn trước thay đổi đồng thời từ ứng dụng khác. Chưa có UI riêng liệt kê record offline/đang dang dở. Không hạ phiên bản/gỡ app hoặc xóa dữ liệu khi trash còn mục.
- Không có hàng đợi xóa nền bền vững mới, tự động recovery sau force-stop hoàn chỉnh, baseline profile hoặc benchmark thực máy. Existing copy recovery được giữ; các mục trên sẽ cần vòng kiểm thử tiếp theo.
- Patch thay thế trực tiếp file Kotlin; nếu mã nguồn đã sửa sau lần tải FILES-MANAGER(1).zip, đối chiếu diff và sao lưu trước.
