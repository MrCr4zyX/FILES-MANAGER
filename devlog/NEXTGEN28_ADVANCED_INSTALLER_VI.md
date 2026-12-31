# Pro Files NextGen 2.8 — Advanced Package Engine (source preview)
Nền duy nhất: Pro_Files_NextGen_2.7_Full_Source_Preview.zip, SHA-256 0d09b72fcf392ce4ec30751c6d36a7e6c8c25f99fb7fa951a4b58de2f0a1266f. Không thay applicationId, versionCode, versionName, signing, SDK, Gradle, engine Drive, SQLite, Vault, MediaStore, chia sẻ, FTP hay View on PC. Lịch sử NEXTGEN27_README_VI giữ nguyên, các giới hạn trước về split được thay thế bởi tài liệu này.

## Tính năng
- APK đơn: giữ ACTION_VIEW/FileProvider, trình cài mặc định Android.
- APKS/XAPK/APKM dạng ZIP tiêu chuẩn: chạm để mở màn hình Phân tích -> hiển thị tên/package/version, bản cài hiện có, thông tin chứng thư APK gốc nếu Android đọc được, split được chọn, dung lượng, OBB. Menu cài đặt và trình xem nén có đường dẫn tương tự. Xem/Giải nén vẫn giữ. AAB không cài trực tiếp.
- Đọc AndroidManifest.xml nhị phân từ từng APK, xác nhận base duy nhất, package/version giống nhau, split không trùng, quan hệ phụ thuộc. Quy tắc ABI theo Build.SUPPORTED_ABIS, giữ một density phổ biến gần màn hình, giữ tất cả language/unknown config và feature (Android xác minh thêm). Bundletool có universal.apk hoặc một cohort splits/ có base duy nhất được hỗ trợ bảo thủ; không giải mã toc.pb, không chọn gói có biến thể mơ hồ. Không dựa vào tên tệp để suy diễn split ID.
- Zip4j mở ZIP thường/ZipCrypto/AES được hỗ trợ; nhập mật khẩu không lưu vào prefs. Không giải mã DRM/gói mã hóa riêng của hãng. Giới hạn 128 APK, 4096 entry, 4 GiB APK; kiểm tra khai báo và byte thực; tạm trong cache riêng với tên sinh an toàn; không giải nén đường dẫn do archive cung cấp. OBB giới hạn 16 mục, 20 GiB, phải là tên main/patch.<version>.<package>.obb. Xuất từng OBB qua CreateDocument để người dùng chọn nơi lưu, không ghi vào Android/obb không được phép; cần đặt OBB theo cơ chế hợp lệ trên thiết bị. Không cam kết cài trọn XAPK có OBB trên Android 11+.
- Cài nhiều APK một session FULL_INSTALL qua PackageInstaller, yêu cầu xác nhận Android (USER_ACTION_REQUIRED từ SDK31), quyền nguồn không xác định qua Settings. Android kiểm tra chữ ký tất cả APK, cấp quyền, tương thích, downgrade và quy tắc cập nhật; không tự gỡ ứng dụng, không cài ngầm, không bypass. Thông tin chữ ký base chỉ tham khảo, không thay thế kiểm tra toàn bộ của Android.
- Callback PendingIntent explicit, receiver không exported, token/session ID riêng; ghi trạng thái phiên vào private prefs, lưu Intent xác nhận trong RAM, người dùng nhấn “Xác nhận qua Android”. Nếu app bị kill sau callback và mất Intent, mở lại mục cài đặt nâng cao để xem/hủy phiên và thử lại. Không tự abandon session sau khi Activity đóng. Giới hạn một phiên hoạt động. Không tự tiếp tục chạy sau force-stop.
- Không tự ghi đè OBB. Hộp thoại lưu hệ thống sẽ xử lý trùng tên; nếu xuất không hoàn tất, kiểm tra/xóa bản dở. Cache APK bị bỏ dở được dọn khi phân tích sau 48 giờ; không lưu mật khẩu.
 
## Test đã thực thi
- Java compiler trên host (source/target 11, runtime JDK 21): PASS hai lớp Java (manifest reader / split selector).
- tools/VerifyPackageEngine.java: PASS fixture binary XML UTF-8/UTF-16, truncated manifest, chọn ABI/DPI, không có ABI, trùng base, thiếu base, sai version, thiếu dependency/feature. Fixture tổng hợp, không phải APK cài được; chưa có kiểm thử với APK thực hoặc Android runtime.
- SQLite fixture 2.7: 50.005 mục, 6 tổ hợp PASS. XML, YAML, TOML hợp lệ.
- Gradle wrapper --version: BLOCKED (Network is unreachable khi tải gradle-9.3.1-bin.zip). Chưa biên dịch Kotlin, chưa chạy Android unit/instrumentation tests, chưa build APK; đây là mã nguồn preview. Không đổi phiên bản build để che lỗi mạng.
- GitHub workflow NextGen Engine - verify chạy thêm test Java host trước Gradle; sau đó Kotlin compile, unit tests, lint như cũ.

## Test trên thiết bị trước khi phát hành
1. APK đơn -> Android system installer như trước; từ chối quyền nguồn lạ, sau khi bật quyền quay lại xác nhận.
2. APKS sao lưu từ Pro Files trên Oppo/MIUI, base+feature+config; phân tích đúng, cài và hủy. Cài thử gói hợp pháp có sai package/version/chữ ký, thiếu feature, sai ABI, multi-base; hệ thống/engine từ chối.
3. Gói bundletool splits/, universal, ambiguous variants; không gắn nhầm biến thể. Thử gói ZIP thường, AES/ZipCrypto đúng/sai mật khẩu, file nén lỗi, quá giới hạn, Zip Slip, mục trùng.
4. XAPK không OBB; XAPK có OBB, chọn thư mục được phép qua file picker, kiểm tra số byte; hủy picker, thiếu dung lượng, lỗi I/O. Không bypass scoped storage.
5. Cài cập nhật giữ dữ liệu, downgrade không được phép, hủy xác nhận, process death, quay màn hình, force-stop và mở lại. Sau khi Android báo thành công kiểm tra app trong App Manager, không báo thành công sớm.
6. Hồi quy SQLite/Drive/MediaStore chia sẻ Messenger/ColorOS và App Manager.
 
## Triển khai
Giải nén toàn bộ source vào branch kiểm thử. Chạy GitHub Actions > NextGen Engine - verify; sau khi PASS mới Build Pro Files Android APK. Cài cập nhật bằng cùng applicationId/chữ ký (không gỡ bản đang dùng). Màn hình Advanced Installer riêng không thay giao diện xác nhận của Android.
