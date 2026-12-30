# PRO Files – bản nâng cấp thử nghiệm Phase 1, 2, 3, 5
Ngày 30/12/2026

## Nguồn và nguyên tắc
- Nguồn: Zfile-manager-dec-29-2026-11-10-26-pm.zip (khớp byte với bản gốc cùng ngày).
- Giữ applicationId, versionCode, signingConfigs, OAuth, Compose, Room và toàn bộ file dự án không liên quan.
- Bỏ riêng thư mục .aistudio chứa ảnh/log lịch sử làm việc, không cần thiết cho Gradle.
- Không sử dụng mã dịch ngược của EX. Toàn bộ thay đổi độc lập trên mã Pro Files.
- Không có APK đã build; đây là source ZIP dùng để mở/import và kiểm thử.

## Đã triển khai ở mức mã nguồn

### Phase 1 – Stability
- Cài đặt > Giao diện & Nền > Phương thức chia sẻ: Trực tiếp (mặc định), MediaStore, Tương thích.
- Direct dùng FileProvider, xác minh khả năng đọc URI; MediaStore mode xác minh URI và MIME.
- Compatibility tạo bản sao byte nguyên vẹn có tên an toàn; dọn tệp tạm sau 24 giờ khi chia sẻ tiếp.
- Compatibility từ trình xem đóng Dialog trước khi gửi sự kiện sang Activity chính; Direct giữ trải nghiệm cũ.
- Kiểm tra phần mở rộng theo MIME, xử lý trường hợp đuôi sai.
- Google Drive media công khai (API >=29, thư mục mặc định hợp lệ): ghi trực tiếp vào collections Images/Video/Audio của MediaStore, IS_PENDING trong lúc ghi, kiểm tra số byte và kết quả finalize, dọn bản ghi do mình tạo nếu thất bại.
- Fallback tải bằng .part và đóng/đổi tên sau khi đủ dữ liệu; không cố ghi đè.
- Phân loại Pictures/Movies/Music/Download; thông báo kết quả đồng bộ thư viện riêng. Không tự công khai tệp thuộc kho riêng.
- Không tự nén hoặc chuyển đổi ảnh. Không cấp quyền rộng cho app nhận. Không thay target SDK 37.

### Phase 2 – Performance
- FileObserver cho thư mục hiện hành + ContentObserver các collection media; đăng ký theo lifecycle STARTED, gộp sự kiện (350ms), chỉ làm mới vùng liên quan.
- Vô hiệu hóa cache thư mục bị thay đổi, đánh dấu Room index cần đối soát; chống trùng yêu cầu refresh và giới hạn refresh ngay sau resume.
- Giữ Coil, Room FTS4, giới hạn cache và thuật toán nhận diện tệp trùng đã có.

### Phase 3 – Transfer
- Nút Tạm dừng / Tiếp tục với copy/move, checkpoint khi đếm, duyệt và stream copy; hủy như cũ.
- Không tự cancel tác vụ truyền/giải nén/nén đang chạy để bắt đầu tác vụ mới.
- Kiểm tra dung lượng và mtime của nguồn sau sao chép; loại bỏ bản ghi thiếu do thao tác lỗi.
- Tạm dừng và tiếp tục chỉ trong phiên tiến trình, không lưu hàng đợi sau khi app bị kill; tốc độ hiện hữu tính trung bình từ lúc bắt đầu (bao gồm thời gian pause).

### Phase 5 – Advanced
- ZIP/JAR, TAR, TAR.GZ/TGZ, GZ, 7Z: list, chọn, giải nén, preview trên viewer hiện tại. Sử dụng Commons Compress + XZ cho TAR/7Z; GZIP Java chuẩn. Không giải nén RAR hay archive có mật khẩu.
- Từ chối path traversal, bỏ qua symlink/hardlink TAR, giới hạn 100.000 mục và 20 GB dữ liệu giải nén, không ghi đè, tệp tạm được dọn khi lỗi. ZIP legacy dọn tệp chưa hoàn chỉnh nếu có lỗi.
- App Manager: danh sách app launcher nhìn thấy qua PackageManager, xem thông tin hệ thống, sao lưu APK/APKS (base/splits) vào Download/PRO_Files_APK, không sao lưu app data.
- PIN mới dùng PBKDF2-HMAC-SHA1 210.000 vòng + salt; giữ khả năng đọc hash SHA-256 cũ. PIN được kiểm tra khi bấm Mở khóa trên worker thread. Giữ biometric hiện có.
- Không nâng cấp mạng Phase 4.
- Kho riêng chưa được mã hóa nội dung tệp; không tự động chuyển đổi hoặc di chuyển dữ liệu cũ, tránh nguy cơ mất dữ liệu.

## Hạng mục chưa hoàn tất / cần tiếp tục
1. Chưa tách ImageViewerActivity riêng; có phương án đóng Dialog trong chế độ tương thích để thử A/B.
2. Chưa xác nhận được Messenger/ColorOS thực tế. Cần thiết bị OPPO và log.
3. Chưa triển khai phân trang toàn bộ thư mục/FTS, index incremental per-row hoặc thumbnail tiling; chỉ observer/lifecycle và invalidation.
4. Chưa có transfer daemon/hàng đợi persistent, resume sau khi process chết, tải song song hoặc resume theo HTTP Range.
5. RAR, archive có mật khẩu, mã hóa tệp Vault bằng khóa Keystore chưa được triển khai; không bật mặc định để tránh lỗi dữ liệu.
6. APK/APKS là bản sao gói cài đặt, không phải bản sao dữ liệu app; không thêm trình cài split.
7. Commons Compress và XZ là hai dependency mới, cần resolve từ Maven khi build.

## Kiểm tra đã thực hiện
- So sánh file với ZIP đầu vào: không thiếu file dự án (trừ .aistudio như đã nêu).
- XML manifest/resources được parse thành công.
- Bổ sung UpgradePhasesTest.kt: MIME/phần mở rộng, GZIP/no-overwrite, path traversal, PIN cũ/mới.
- Cập nhật ca test Share/Cloud có test hook cho chế độ mới.
- Gradle wrapper đã được gọi nhưng không tải được Gradle 9.3.1 do Network is unreachable. Không có Android SDK hoặc Gradle cache trong máy này.
- Chưa compile Kotlin/Android, chưa chạy unit tests hoặc instrumentation, chưa build APK. Không coi bản này là release đã kiểm thử.

## Hướng dẫn trên máy có Android Studio hoặc CI
1. Sao lưu source và APK đang dùng trước khi thử.
2. Giải nén ZIP vào thư mục mới (không ghi đè bản đang chạy). Mở thư mục có settings.gradle.kts.
3. Giữ cấu hình SDK, Google Drive secrets và khóa ký từ dự án hiện tại. Đồng bộ Gradle, cài SDK tương ứng với compileSdk 37 nếu chưa có.
4. Chạy trên Windows bằng Gradle tích hợp trong Android Studio hoặc terminal có bash: bash gradlew :app:testDebugUnitTest :app:assembleDebug.
   Nếu máy dùng Windows không có bash, mở Gradle tool window trong Android Studio và chạy các task tương ứng.
5. Rà lỗi biên dịch nếu có, chạy instrumentation trên điện thoại. Không cài APK có khóa ký khác lên bản đang dùng bằng cách gỡ ứng dụng nếu chưa sao lưu dữ liệu.
6. Thử cùng một JPG/PNG trên OPPO: chọn từng chế độ chia sẻ từ thư mục, từ viewer, nhiều ảnh; Messenger nổi/toàn màn hình và Zalo; kiểm tra cả MIUI.
7. Tải ảnh Drive, xem Pictures/PRO_Files_Cloud và thư viện; kiểm tra ảnh trùng tên, hủy/mất mạng, kích thước tệp.
8. Kiểm tra tạo/xóa tệp từ ứng dụng khác khi Pro Files mở thư mục. Kiểm tra pause/continue/cancel copy, copy file lớn, move khác ổ.
9. Kiểm thử TAR/7Z/GZ có tên Unicode, file bị hỏng, đường dẫn hiểm, không ghi đè dữ liệu; kiểm tra App Manager và PIN cũ trước khi nâng cấp.
10. Dùng adb logcat -v time PROFilesMedia:D AndroidRuntime:E *:S để lấy log liên quan. Che thông tin đường dẫn/tên riêng tư trước khi gửi.
