# Pro Files NextGen 2.9 — Stability & Performance (source preview)
Nguồn nền: FILES-MANAGER.zip ngày 31/12/2026. Không đổi applicationId, quy trình ký APK, Gradle wrapper, workflow version/tag, trình cài APK/APKS/XAPK hay các chức năng không liên quan.

## Cài đặt mã nguồn
- Bản Full Source chứa toàn bộ source project (không chứa .git, cache build, APK đã biên dịch).
- Bản Patch chứa đúng các tệp đã sửa/thêm, giữ cấu trúc thư mục. Sao lưu repo hiện tại, giải nén vào thư mục gốc repo, ghi đè các tệp cùng tên, rồi commit. Không chép cả Full và Patch; chọn một.
- Không xóa dữ liệu ứng dụng hay uninstall nếu cần giữ các dữ liệu Drive/Thùng rác hiện tại. Dùng cùng chữ ký APK và versionCode hợp lệ của workflow khi cập nhật.

## Thay đổi
1. Safe File Engine: staging tên riêng trước xuất bản; kiểm tra toàn bộ byte bản sao fallback trước ghi đè và trước xóa nguồn khi di chuyển; nhật ký AtomicFile trước khi chuyển đích cũ thành .tmp_old_UUID. Nếu bị gián đoạn và đích mất, khôi phục bản sao lưu; nếu cả đích và backup tồn tại, giữ cả hai cho người dùng kiểm tra. Không xóa tự động tệp không xác định. Ngăn xóa nhầm do so sánh prefix Thùng rác, kiểm tra alias đường dẫn, khóa các thao tác xóa/khôi phục/paste trong repository và đồng bộ lại cache khi batch lỗi/cancel. Đường dẫn gốc lưu theo bộ nhớ hiện tại.
2. Recycle Bin 2.0: SQLite recycle_bin_v29.db lưu đường dẫn gốc, thời gian, thông tin inode/device (fallback size/mtime) trước khi chuyển; cập nhật identity khi copy cross-volume. Nút Khôi phục ở thanh lựa chọn trong Thùng rác. Không ghi đè nếu vị trí gốc đã có tệp. Khôi phục được sau đóng ứng dụng nếu tệp và quyền truy cập còn hợp lệ. Tệp đã xóa trước bản này chưa có nhật ký gốc; dùng Di chuyển thủ công cho mục cũ. Không tạo lại đường dẫn gốc nếu đường dẫn có alias không hợp lệ.
3. Transfer Engine 3.0: giữ checkpoint 8 MiB và resume local copy đủ điều kiện; xác minh bản tạm và thay fallback ghi trực tiếp đích bằng publish cùng thư mục. Drive: lưu cố định đích/phương thức tải, ghi SHA-256 của bản tải file trước rename, kiểm tra bản đã xuất bản/đã tải đủ sau mở lại; tránh tên bản sao mới trong khoảng commit. Public media: lưu URI MediaStore và trạng thái trước khi công bố IS_PENDING=0, dùng lại hàng đã hoàn tất, chỉ xóa hàng pending chưa hoàn chỉnh do tác vụ tạo. Upload vẫn dùng resumable session và không tự tạo session mới nếu kết quả cũ không rõ. Force-stop: mở lại app và nhấn Tiếp tục trong hàng đợi.
4. SQLite Index Engine: snapshot NAME/TYPE tái sử dụng tối đa 15s nếu dấu sửa đổi thư mục còn khớp; tối đa 4 snapshot cache/64 MiB (không tính snapshot đang được tab dùng); reference count, cleanup khi hủy, đóng, invalidate hoặc memory pressure; DATE/SIZE luôn quét; vẫn dùng rowid keyset 300 mục/trang. Nút Tất cả tải tối đa 3.000 mục/lần để tránh allocation quá lớn.
5. Thẻ thông báo: mức trong suốt 3/10, độ đục 70%, NOTICE_BACKGROUND_ALPHA=0.70f. Màu chữ/tint và hiệu ứng kính mờ giữ nguyên.

## Kiểm thử
- Host Python SQLite: 6 tổ hợp sắp xếp với 50.005 tên, không thiếu/trùng hàng, query plan dùng rowid; PASS.
- Host Python SQLite: schema Thùng rác, lưu và đọc lại đường dẫn/identity qua kết nối mới, xóa record; PASS.
- Thêm NextGen29SafetyTest.kt (Robolectric): khôi phục qua repository mới, trùng tên, prefix, kiểm tra bản sao, rollback ghi đè, snapshot lease, Drive destination/publication, opacity.
- Đã thử Gradle :app:testDebugUnitTest :app:assembleDebug; thất bại trước biên dịch do services.gradle.org Gradle 9.3.1 Network is unreachable. Chưa chạy được bộ test Android/Robolectric, chưa xác nhận APK build thành công. Cần chạy workflow Check NextGen/Build APK trên GitHub và thử trên điện thoại.

## Giới hạn vẫn còn (chưa gọi là bản ổn định sản xuất)
- Không tự động tiếp tục mọi kiểu MOVE, ghi đè, thư mục ẩn/riêng hoặc mọi copy cross-volume từ đúng byte sau force-stop. Khi trạng thái không rõ, giữ nguồn/đích/backup thay vì tự xóa. Các file staging bị ngắt đột ngột có thể cần kiểm tra thủ công; chưa dọn tự động khi không chứng minh được an toàn.
- Public media chưa tiếp tục từ offset: hàng pending chưa hoàn chỉnh sẽ tải lại; hàng đã công bố được nhận biết bằng URI và kích thước. Khoảng insert MediaStore trước khi lưu URI vẫn có thể để lại một hàng pending. Drive session hết hạn hoặc file đã thay đổi yêu cầu kiểm tra và quyết định thủ công.
- Lần mở thư mục lớn đầu tiên vẫn phải đọc toàn bộ tên từ filesystem; UI giữ các trang đã tải và cache không thay thế chỉ mục filesystem lâu dài. Tái sử dụng snapshot NAME/TYPE chỉ dựa trên mtime + TTL/invalidation; làm mới để quét lại nếu tệp bên ngoài thay đổi.
- Kiểm tra dữ liệu mạnh làm tăng I/O của đường fallback; thao tác rename trực tiếp vẫn nhanh. Không thể bảo đảm tuyệt đối trước chỉnh sửa đồng thời bởi ứng dụng bên ngoài, mất điện, lỗi phần cứng hoặc hệ thống tập tin không hỗ trợ.
- Chưa thay đổi bảo mật FTP/Web, theo đúng phạm vi yêu cầu lần này.
