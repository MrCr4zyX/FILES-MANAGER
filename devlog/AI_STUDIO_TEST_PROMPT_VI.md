# PROMPT KIỂM THỬ — PRO FILES NEXTGEN ENGINE 2.5 + APP MANAGER 2.0

Bạn là Senior Android Engineer / QA chuyên Kotlin, Jetpack Compose, Room,
Media3, Android Storage, MediaStore, PackageManager và Google Drive REST API.

Tôi cung cấp mã nguồn Pro Files – NextGen Engine 2.5 + App Manager 2.0. Hãy
thẩm định, biên dịch, kiểm thử và khắc phục mọi lỗi có căn cứ ngay trên dự án
này, ưu tiên chạy ổn định Android 11 MIUI và Android 16 ColorOS 16 OPPO.
Đây là bản tích hợp chưa được xác nhận build: môi trường tạo mã không tải được
Gradle 9.3.1. Không coi các test là PASS nếu chưa thực sự chạy.

## 1. Quy tắc
- Không thay applicationId/namespace, signingConfig, keystore, GitHub Secrets,
  versioning tự động, OAuth client hoặc tài khoản Google. Không đổi target/
  compile SDK 37 hay Gradle/AGP trừ khi chỉ rõ blocker và xin ý kiến.
- Không viết lại toàn bộ app, không đổi giao diện chung, không thêm SMB/SFTP/WebDAV,
  không nhân bản trình xem ảnh; giữ Activity/viewer cũ và fix Archive UI 2.1.
- Không phá MediaStore share và luồng downloadPublicMedia đã chữa lỗi trên OPPO.
  Phải giữ lựa chọn SMART, MediaStore, FileProvider. Chia sẻ ảnh gốc, không
  nén để chữa lỗi; không publish dữ liệu kho riêng tư ra Gallery.
- Không ghi token, OAuth URL chứa bí mật, URI riêng tư, danh sách app vào log.
- Không cấp quyền root, Accessibility hoặc gỡ ứng dụng im lặng. Hệ điều hành
  phải hiển thị xác nhận gỡ cài đặt. Usage Access là tùy chọn.
- Sửa lỗi tại chỗ, giữ diff nhỏ. Kiểm tra source, không chỉ viết báo cáo hoặc mock UI.

## 2. Build gate
Kiểm tra Gradle/JDK21/SDK37, dependency Media3/OkHttp, Compose APIs, Room SQL/KSP;
chạy:
    gradle :app:compileDebugKotlin :app:testDebugUnitTest :app:lintDebug --no-daemon --stacktrace
    gradle :app:assembleDebug --no-daemon --stacktrace
(nếu không có Gradle cài sẵn dùng ./gradlew; cần giữ khóa debug hiện tại khi build APK).
Chạy toàn bộ test cũ và NextGen25EngineTest. Thêm test hồi quy thật cho lỗi phát hiện.
Không bỏ test, đổi assertion, suppress lint hàng loạt hoặc hạ targetSdk để qua build.
Phân biệt compile/lint/test/assemble/device test. Nếu môi trường không có Android SDK
hoặc không có thiết bị, cung cấp log lỗi và cách chạy trên GitHub, không bịa kết quả.

## 3. Các nhóm kiểm thử bắt buộc
A. SHARE VÀ MEDIASTORE (P0)
- OPPO ColorOS 16: cùng một ảnh PNG 6 MB, JPG, WEBP/GIF và video, share ở thư mục
  và viewer qua Messenger cửa sổ nổi; test SMART và MediaStore, FileProvider fallback.
- Kiểm tra ACTION_SEND, ClipData, grant read, MIME chính xác, content URI,
  khả năng đọc stream từ app nhận và vòng đời sau đóng viewer.
- Share từ Gallery và từ Pro Files; download từ Drive → xuất hiện trong Gallery,
  không có row rác/ảnh trùng; dữ liệu ảnh gốc có SHA-256 khớp.
- Thử ảnh trong vault, bảo đảm không có bản sao public ngoài thao tác có chủ ý.

B. DRIVE VIDEO / CLOUD (P1)
- MP4 fast-start, MP4 moov cuối, H.264/H.265, seek đầu/giữa/cuối, đổi hướng,
  toàn màn hình, thoát dialog, đổi tài khoản, token hết hạn, mạng mất/chậm.
- Test cold/warm cache cùng revision và account, file sửa nội dung, shortcut.
  Kiểm tra cache 256 MiB, xóa cache, không lộ token, redirect HTTPS.
- Đo first frame ms (log CloudMedia25), rebuffer count/duration, seek ms, PSS
  và lưu lượng. So với 2.1 trên cùng file/mạng, không tuyên bố tăng tốc thiếu số đo.
- Download thường khi timeout; kiểm tra .part được dọn, retry có giới hạn,
  không ghi đè file. Upload pause/resume liên tục; không có hai job cùng session.
  Báo rõ download retry bắt đầu lại, upload kill process chưa durable.

C. DIRECTORY / INDEX (P1)
- Thư mục 300/301/3.000/10.000/50.000 mục; list/grid, ẩn/hiện file ẩn,
  sort tên/loại/ngày/dung lượng 2 chiều, Tải thêm/Tất cả, tìm kiếm ở trang chủ,
  quay lại, nhiều tab, SD card và quyền bị thu hồi. Không thiếu/trùng mục.
- Select all chỉ mục đã tải, không áp dụng tác vụ xóa lên mục chưa chọn.
  Thử sau load thêm, đổi sort, có file được thêm/xóa/đổi tên lúc tải.
- Test tên chứa %, _, Unicode tiếng Việt, xóa/đổi tên cả nhánh có thư mục con,
  index incomplete phải live search; không index thư mục riêng tư.
- Đo thời gian trang đầu và PSS trước/sau; phân biệt danh sách tên O(n) với paging SQL.

D. TRANSFER QUEUE (P0)
- Sao chép file nhỏ/lớn, file 0 byte, nhiều thư mục lồng nhau và thư mục rỗng.
- Pause, nhanh Pause/Resume, đưa app về Home, vuốt task, mở lại, tắt tiến trình,
  Android force stop rồi mở thủ công và resume từ Cài đặt; reboot; API 24/30/36.
- Test task >500, hết dung lượng, rút SD, quyền thông báo, Android foreground
  dataSync timeout, nguồn sửa/xóa, đích đã tồn tại, alias/symlink, copy vào
  chính thư mục con, tên trùng. Đối chiếu SHA-256 từng file và không mất nguồn.
- Kill lúc viết checkpoint, trước/sau publication, trước khi dọn journal.
  PUBLISHING chỉ được nhận đích nếu byte khớp. Đích mơ hồ không được xóa/ghi đè.
  Không nói move, conflict resolution hoặc cloud transfer đã durable khi chưa có.

E. ARCHIVE (P0)
- UI viewer đủ chữ ở màn hẹp, font scale 1.3/1.5; chọn ZIP tại thư mục có
  Giải nén đến / Extract to; chọn đích, giải nén từng entry, thư mục, hủy.
- Fixture ZIP thường, ZIP AES/ZipCrypto mật khẩu đúng/sai, RAR4/RAR5 nếu
  thư viện hỗ trợ, 7z, file hỏng, archive lớn, entry ../ hoặc absolute,
  symlink, trùng tên. Không giải nén ra ngoài đích hoặc overwrite trái phép.
  Ghi rõ format nào không hỗ trợ; không tự thêm parser rủi ro.

F. APP MANAGER 2.0 (P1)
- User/system/updated system/disabled app, tìm tiếng Việt/package, sort các cột,
  list nhiều app, cập nhật cài/gỡ rồi quay lại. Quyền package visibility phù hợp.
- Usage Access chưa cấp/cấp/thu hồi; không hiển thị 0 như số liệu thật khi thiếu quyền.
  Kiểm tra storage stats, permissions đã cấp/chưa cấp, không chỉnh sửa quyền ngầm.
- App có APK đơn, split APK, app cập nhật trong lúc backup, không đủ dung lượng,
  cancel backup hàng loạt. Kiểm tra tên file, ZIP base+split, hash từng APK,
  pending MediaStore cleanup khi fail; Android 7–9 app-specific fallback.
- Mở ứng dụng và System App Info. Gỡ app người dùng bắt buộc xác nhận hệ thống;
  không gỡ chính Pro Files hay app hệ thống. Sao lưu chỉ code, không data/login.
  Không coi bundle tự xuất là file cài multi-split tương thích mọi thiết bị.

G. HIỆU NĂNG / HỒI QUY
- List/grid thumbnail video/APK/PDF, scroll nhanh, xoay màn hình, background,
  low-memory, GIF, ảnh lớn, cache clear. Theo dõi crash/ANR/leak thật.
- Thử favorites, recent, recycle bin, personal space/vault, tìm kiếm, copy/move,
  rename/delete, dark/light, landscape, Drive login, local viewer, archive.
- Không xóa dữ liệu thật và không thay khóa ký khi kiểm thử cài đè.

## 4. Đầu ra
1. Báo cáo bảng: Hạng mục | PASS/FAIL/BLOCKED/NOT RUN | Bằng chứng log/test | Mức P0-P2 | Sửa ở đâu.
2. Danh sách file đã chỉnh, nguyên nhân lỗi và diff tóm tắt.
3. Lệnh kiểm thử + kết quả thực tế; số đo có thiết bị, file, mạng và baseline.
4. ZIP source/patch đã sửa, không chứa secret/keystore/log nhạy cảm.
5. Chốt GO/NO-GO: P0 chưa đạt hoặc compile thất bại thì không phát hành.
   Các giới hạn chưa hoàn thành ghi rõ và đề xuất 2.5.1, không đánh dấu hoàn tất giả.
