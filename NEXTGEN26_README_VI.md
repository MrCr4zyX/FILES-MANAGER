# Pro Files – NextGen Engine 2.6 + App Manager 2.1 (source preview)

Nền duy nhất: file-manager-dec-30-2026-6-42-56-pm.zip. Không thay versionCode, versionName, applicationId, Gradle/SDK, khóa ký, workflow build. Không thêm SMB/SFTP/WebDAV. 
Không mã hóa lại Kho cá nhân; không thay mặc định truy cập ẩn danh FTP/HTTP. Không sửa engine MediaStore chia sẻ ảnh hay luồng tải media công khai từ Drive.

## Đã triển khai trong mã
- APK/APKS/XAPK/APKM/AAB: nhất quán phân loại, MediaStore SQL và bộ lọc index cũ (không cần xóa DB).
- Split APK: Activity riêng, quyền REQUEST_INSTALL_PACKAGES theo lựa chọn người dùng, phiên PackageInstaller, yêu cầu xác nhận hệ thống. Chỉ ZIP chứa APK thuần, tối đa 128 APK / 4 GiB, không hỗ trợ OBB, bundle mã hóa hoặc AAB cài trực tiếp; Android kiểm tra chữ ký, phiên bản, package và bộ split. Không tự gỡ ứng dụng cũ.
- App Manager: cache 128 icon, thông báo kết quả trống, chỉ hiện Sao lưu khi đã chọn, lịch sử 100 bản sao lưu mới (tên/vị trí/ngày; không đảm bảo file còn tồn tại).
- Directory: giữ tự tải trang khi cuộn đã có trong bản 18:42, cache snapshot tên/loại 5 giây, 6 thư mục / 30.000 tên tối đa, bỏ qua cache khi refresh, observer thay đổi và private storage; SIZE/DATE luôn quét lại. Không thay thứ tự sắp xếp, không tải trước toàn bộ FileItem.
- Drive: tải thường retry tối đa 2 lần, nối từ byte đã nhận chỉ khi có strong ETag, Range/If-Range và Content-Range khớp; nếu phản hồi full 200 thì ghi lại từ đầu. Dọn .part trong finally; không đổi luồng tải public MediaStore. Video: điều chỉnh profile buffer theo low-RAM, phần trăm đã đệm, retry giữ vị trí, ghi nhớ vị trí theo khóa revision/session đã băm (tối đa 100).
- Giao diện: footer archive thích ứng độ rộng/font, hành động tạo thư mục đích cuộn ngang nếu hẹp, footer Drive ngắn, chú giải dung lượng trang chủ cuộn ngang, ghi chú từ Homepage lưu thư mục Pro Files Notes riêng.
- PC: sửa nhãn số IP và số hoạt động theo nhật ký gần đây; không tuyên bố đó là số socket đang kết nối. QR, FTP, HTTP và cấu hình đăng nhập giữ nguyên.
- RAM: giảm kích thước decode GIF (1024 low-RAM, 2048 thông thường) ở viewer độc lập/local/Drive; không nén hoặc sửa tệp gốc. Giới hạn lượng thành phần và kích thước khai báo của tài liệu ZIP, giới hạn RTF và shared strings bảng tính. Tài liệu vượt giới hạn cần mở bằng ứng dụng chuyên dụng.

## Những giới hạn còn lại
- Chưa build được trong môi trường bàn giao: Gradle wrapper không tải được 9.3.1 (Network is unreachable), thiếu Android SDK/emulator. Đây là bản preview mã nguồn, không xác nhận chạy ổn định.
- Directory: lần đầu vẫn phải liệt kê/sắp xếp tên toàn bộ thư mục; chưa phải cursor paging thực sự theo thứ tự sort từ SQLite, chọn tất cả vẫn áp dụng mục đã tải. Không nâng cấp theo hướng index-first có thể làm thiếu các mục bị loại trừ khỏi index.
- Cloud: resume chỉ trong cùng tác vụ đang chạy và khi server cung cấp strong ETag phù hợp; chưa lưu hàng đợi upload/download bền vững sau process death/force-stop. Cache và vị trí video theo session hiện tại có thể không dùng lại khi token thay đổi. Không tuyên bố buffer nhanh hơn trước khi đo.
- Split APK: gói không tương thích thiết bị, thiếu split, OBB hoặc chữ ký khác sẽ không cài; cần kiểm thử PackageInstaller và quyền trên Android 11/16. Không khôi phục thông tin đăng nhập/dữ liệu app. Nếu Activity bị đóng, không đảm bảo tiếp tục session cài đặt.
- Không phải bộ test hoàn chỉnh toàn bộ UI. Thêm 5 unit tests (tổng 118) và 1 instrumentation test (tổng 2) chưa chạy được.

## Cách cập nhật
1. Commit/backup repo hiện tại trước. Gói PATCH chỉ chép đè theo đúng đường dẫn từ root repo bản 18:42; không xóa file cũ.
2. Push branch kiểm thử và chạy NextGen Engine - verify trên GitHub Actions: compile Kotlin, unit tests, lint.
3. Build debug bằng workflow build APK hiện có, giữ chữ ký. Không gỡ phiên bản đang dùng để tránh mất dữ liệu.
4. Test regression trên Oppo ColorOS 16 và MIUI Android 11. Test với dữ liệu bản sao, không dùng tài liệu quan trọng.

## Checklist bắt buộc
- APK/APKS/XAPK/APKM/AAB: danh mục, tìm kiếm/đếm, backup → lịch sử → cài một APKS tự sao lưu; từ chối file gói OBB, gói lỗi, chữ ký khác; quyền unknown sources và nút hủy.
- Drive: ảnh tải về Gallery, chia sẻ Messenger từ thư mục và viewer; tài liệu thường mất mạng, ETag/Range khớp/không khớp, HTTP 200 fallback, không lưu bản cuối thiếu dữ liệu. Video xoay, fullscreen, retry, nhớ vị trí, cache.
- Thư mục 1k/10k/50k file: mở lần đầu, mở lại, đổi tên/xóa qua app khác, đổi sort, ẩn file ẩn, tải trang, không chọn nhầm.
- Archive: nút thanh chọn và nút viewer, hẹp/landscape/font lớn, tạo thư mục, mật khẩu, tránh path traversal, giải nén đúng.
- App Manager: chuyển tab, filter, backup nhiều app, hủy, history, quyền ứng dụng; đo cuộn/RAM.
- PC: QR và Anonymous vẫn giữ nguyên; nhãn nhật ký rõ ràng. Kho cá nhân: PIN/sinh trắc giữ nguyên.
- Tài liệu lớn/GIF, dark/light, tất cả màn hình: không crash, không cắt nút, và kiểm tra bộ nhớ.

## Kết quả đã chạy cục bộ
- Kiểm tra XML, YAML, TOML: PASS về cú pháp.
- SQLite fixture: APK/APKS/XAPK/APKM/AAB được chọn đúng; ZIP không được chọn; index cũ sửa phân loại theo extension.
- Đối chiếu byte: VaultSecurityUtils, VaultLockComponents, WifiNetworkUtils, hai server FTP/HTTP, ViewOnPcServerService, PreferencesRepository, MediaStoreSync/MediaMutationSync và hàm downloadPublicMedia trở về sau giữ nguyên.
- Kiểm tra diff whitespace và ZIP: PASS.
- Compile/test/lint/APK: BLOCKED tại tải Gradle, trước compile. Chưa có kết quả thực thi các Kotlin tests.
