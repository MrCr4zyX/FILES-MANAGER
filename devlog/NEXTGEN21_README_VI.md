# Pro Files – NextGen Engine 2.1 | Integration preview

Nền: Pro_Files_NextGen_Stage3_6_Partial.zip + dọn nút trình xem ảnh độc lập.
Phạm vi: không SMB, SFTP, WebDAV; giữ applicationId, targetSdk và các cấu hình build/signing của nền.

## Cài đặt bản vá
1. Tạo branch backup trên GitHub/PC. Giải nén ZIP bản vá vào thư mục tạm.
2. Merge/copy thư mục app/ vào thư mục gốc repository đã áp dụng Stage 3–6. Chép đè file cùng tên; không xóa file khác.
3. app/build.gradle.kts bổ sung 2 dependency. Nếu repo thực tế đã thay đổi cấu hình ký hoặc build, giữ cấu hình của bạn và chỉ thêm:
   implementation("net.lingala.zip4j:zip4j:2.11.5")
   implementation("com.github.junrar:junrar:8.1.2")
4. Thêm/commit các file mới, build debug trên GitHub. Không xóa dữ liệu ứng dụng trong lần thử đầu.
5. Bản full source là snapshot độc lập từ nền Stage 3–6, không thay thế .git, workflow hoặc cấu hình riêng trong repo đang dùng.

## Các hạng mục đã tích hợp (chưa chạy build Android)
- UI: bỏ nút Trình xem độc lập, giữ nút chia sẻ và mở ngoài. Sửa status/nav inset của Activity thử nghiệm.
- Smart Share: mặc định khi chưa có cấu hình; giữ nguyên MediaStore nếu user đã chọn. Ảnh/video công khai ưu tiên MediaStore URI; FileProvider fallback; không nén ảnh.
- Media mutation: thông báo MediaScanner theo đường dẫn bị đổi khi rename/copy/move/delete/trash, batch rename, lưu xoay ảnh, extraction hoàn tất từng tệp. Bounded mỗi đợt, không quét toàn bộ máy; việc xóa bản ghi cũ phụ thuộc MediaScanner/ROM. Không xuất media riêng tư hoặc tệp ẩn.
- Viewer: giữ gallery hiện tại, compose thêm một trang lân cận, giảm animation thumbnail, cập nhật callback theo ảnh hiện tại và giữ cache key có mtime/size. Chưa benchmark RAM/FPS.
- Browser: hiển thị 300 mục/lần với nút Tải thêm/Tất cả; full listing vẫn được đọc và sort trước để giữ tính đúng của selection, thứ tự và slideshow. Tối ưu tính key sort một lần. API index keyset có freshness guard. CHƯA có SQL/UI streaming pagination hoàn chỉnh; API không thay thế listing live.
- Copy queue: tự dùng journal đối với COPY tệp cục bộ không xung đột tên/đích, ngoài private/hidden. Checkpoint 8 MiB, so khớp prefix khi resume, không xóa nguồn, không ghi đè đích. Trong Cài đặt > Hàng đợi sao chép / Khôi phục, Tiếp tục có thể chạy lại sau process death. Bỏ hàng đợi chỉ xóa phần tạm/journal, không xóa tệp đích. Dừng là giữ checkpoint. Các thao tác MOVE, thư mục, overwrite, tải lên/tải xuống Drive vẫn dùng engine cũ. Chưa foreground service/WorkManager. Khi filesystem không hỗ trợ hard link, xuất bản bằng exclusive create + copy lại, thêm I/O; nếu app bị kill giữa lúc xuất bản, đích có thể còn dang dở và phải kiểm tra thủ công, không tự ghi đè.
- Archive: ZIP/JAR mật khẩu qua Zip4j, RAR/RAR5 qua junrar 8.1.2, 7z mật khẩu qua Commons Compress. Mật khẩu chỉ giữ trong state màn hình (không lưu disk). Plain ZIP giữ engine cũ. Chọn Nhập mật khẩu gói nén > Áp dụng rồi xem/giải nén. Không tạo symlink hoặc overwrite dữ liệu khi dùng adapter mật khẩu. Giới hạn 100.000 mục, 20 GiB dữ liệu giải nén, 128 MiB preview. RAR5 đặc biệt, solid/multi-volume, password/header và dictionary lớn cần kiểm thử thiết bị; không cam kết tất cả biến thể. Không nén RAR/7Z hoặc tạo ZIP mã hóa trong bản này.
- Test: NextGen21EngineTest.kt cho Smart config, private-path, resume prefix, no-overwrite và ZIP AES. Chưa chạy test.

## Kiểm thử tuần tự
- Build trước: ./gradlew :app:testDebugUnitTest :app:assembleDebug (Windows: gradlew.bat nếu repo có; dùng CI hiện tại nếu không).
- OPPO: chọn Smart Share; gửi PNG 6 MB, JPG, nhiều ảnh, PDF qua Messenger/Zalo. Nếu Smart chưa thích hợp, chọn lại MediaStore (manual mode cũ). So sánh MIUI Android 11. Mở rồi gửi từ Gallery app; tải Drive về, kiểm tra Gallery.
- File mutations: chỉ dùng ảnh test; sao chép, chuyển, đổi tên, xóa, kiểm tra cả Gallery và Pro Files. Không xóa data app.
- Queue: dùng tệp test 100 MB+, đích chưa tồn tại. Sao chép > dừng/kill app > mở Cài đặt > Hàng đợi > Tiếp tục. So SHA-256 nguồn và đích; thử nguồn sửa, đích xuất hiện giữa chừng. Không thử với dữ liệu quan trọng. Nếu crash khi xuất bản và đích có sẵn, kiểm tra tay, không ghi đè.
- Archive: thử ZIP AES/ZipCrypto, 7z encrypted headers, RAR4, RAR5; mật khẩu đúng/sai; chọn một tệp; archive traversal/links; thử trong thư mục test. Giữ tệp gốc. Các entry đã giải nén trước khi lỗi/cancel vẫn có thể tồn tại; không có rollback toàn gói.
- Browser: thư mục 1.000/10.000 mục, sort tên/size/date/type, Tải thêm/Tất cả, chọn nhiều, quay lại, search. Kiểm tra số mục thực, RAM và tốc độ bằng thiết bị thật.
- Giữ nhật ký build/test; nếu fail, gửi log lỗi Gradle và stacktrace.

## Kết quả xác minh
Đã kiểm tra diff, các đường dẫn gọi mới, nội dung ZIP và các thay đổi nguồn. Đã chạy lệnh Gradle nhưng wrapper không tải được gradle-9.3.1-bin.zip (Network is unreachable); chưa có bằng chứng compile, unit test pass hay APK chạy ổn định. Đây là preview tích hợp, không phải bản release đã xác thực.

Dependency: Junrar 8.1.2 (RAR5/RAR7 hỗ trợ từ nhánh 8.x; version này vá vấn đề đường dẫn liên kết nêu tại GHSA-ccq9-hw6f-p9cm). Không gọi API extract-to-folder của Junrar, chỉ đọc entry và ghi giới hạn vào đích đã kiểm tra. Tham khảo: https://github.com/junrar/junrar/blob/master/CHANGELOG.md ; https://github.com/junrar/junrar/security/advisories/GHSA-ccq9-hw6f-p9cm ; https://github.com/srikanth-lingala/zip4j
