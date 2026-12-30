# Pro Files – NextGen Engine 2.5 + App Manager 2.0
Bản tích hợp nguồn để kiểm thử, ngày 30/12/2026.

## Nguồn gốc
Dựa trên ZIP người dùng gửi mới nhất: file-manager-dec-30-2026-11-05-36-am (2).zip.
Giữ applicationId, namespace, minSdk 24, target/compile SDK 37, Gradle 9.3.1,
cấu hình ký và workflow build APK vốn có. Không thêm SMB/SFTP/WebDAV.
Không đổi versionCode/versionName vì workflow hiện tại có cơ chế cấp số riêng.
Bản 2.5 là nhãn engine, không phải xác nhận phát hành ổn định.

## Hạng mục
| Hạng mục | Đã tích hợp vào nguồn | Giới hạn cần kiểm thử |
|---|---|---|
| Chia sẻ ảnh/Drive → Gallery | Giữ nguyên SMART/MediaStore và đường downloadPublicMedia đã hoạt động trên ColorOS | Test chống hồi quy cả 2 luồng và quyền URI chỉ đọc; không nén ảnh gốc |
| Video Google Drive | Media3 + OkHttp HTTP Range, buffer 12–30 giây, target 12/32 MB, cache riêng tư LRU 256 MiB theo session + revision, lifecycle/retry, log first frame | Mạng/rate limit/codec vẫn ảnh hưởng; cache không dùng khi thiếu revision hoặc shortcut; không tuyên bố nhanh hơn trước khi đo; URL/token không ghi log |
| Cloud transfer | Retry tối đa 2 lần cho lỗi mạng transient ở đường tải thường; upload pause/resume đợi job cũ kết thúc, progress giới hạn tần suất | Retry download bắt đầu lại, không resume byte sau khi kill; MediaStore download giữ nguyên; upload session đang ở RAM, chưa durable |
| Directory paging | 300 FileItem mỗi lượt, snapshot tên sắp xếp, Tải thêm/Tất cả, invalidation khi mtime đổi | Vẫn phải liệt kê/sort toàn bộ tên ban đầu; không phải SQL cursor paging; chọn tất cả chỉ mục đã tải; album/viewer chỉ các item hiện có; Tất cả có thể tăng RAM |
| File Index 2.x | Xử lý prefix có ký tự %/_ theo literal, loại bỏ stale subtree, reconcile thư mục quan sát, index incomplete → live search | Không khẳng định index toàn cây luôn fresh; giới hạn scan hiện có giữ nguyên; chưa thiết kế lại DB |
| Local Transfer Queue | Queue checkpoint cho copy đủ điều kiện (tệp + cây thư mục không xung đột), kiểm tra từng byte prefix; foreground dataSync cho batch đến 500 file; pause/stop; khôi phục từ Cài đặt; tránh ghi đè đích | Move/conflict/vault/link/đường alias/nhóm quá lớn dùng engine cũ; >500 tác vụ không chạy nền tự động; force stop thì mở lại và resume thủ công; commit batch không atomic khi kill; FAT có fallback công bố không atomic, đích mơ hồ phải kiểm tra thủ công |
| Thumbnail/RAM | Chia chung 3 permit video/APK/PDF, Coil 10% heap low-RAM, 15% máy thường | Giữ giới hạn disk ảnh trong cài đặt; cần đo RAM/PSS, scroll và ANR |
| Archive | Giữ UI Extract to ở menu/thanh công cụ và archive viewer sửa ở 2.1, các helper ZIP/RAR/password đang có | Không thêm parser RAR5/7z mã hóa mới; format hỗ trợ phụ thuộc thư viện; test fixture thật, sai mật khẩu, zip-slip, hủy |
| App Manager 2.0 | Danh sách user/system, tìm app/package, sort tên/dung lượng APK/ngày/sử dụng gần đây, mở app/thông tin hệ thống, quyền đã cấp, dung lượng nếu có Usage Access, batch export APK/split APKS, share, gỡ user app với xác nhận hệ thống | Backup mã APK chứ không sao lưu data/login; split bundle là ZIP chứa base + splits, không cam kết tương thích mọi installer; chưa tích hợp bộ cài multi-split/restore tự động, không root, không gỡ ngầm. Android 7–9 lưu vùng app-specific; khi gỡ Pro Files có thể mất backup tại đó. |
| CI | Workflow NextGen Engine - verify, test mới NextGen25EngineTest | Chưa biên dịch/ chạy được vì không tải được Gradle trong môi trường tạo gói; không xác nhận APK chạy thực tế |

## Triển khai
1. Sao lưu/commit source GitHub đang hoạt động (hoặc tạo branch nextgen-2.5).
2. Dùng PATCH nếu repo đúng bản gốc kể trên. Giải nén, chép đè các file bên trong
   vào đúng đường dẫn từ thư mục gốc repo. Có app/, .github/workflows/check-nextgen.yml,
   README và prompt kiểm thử. Không xóa file khác, không thay keystore hoặc GitHub secrets.
   Nếu repo đã được chỉnh sau bản ZIP gốc, diff từng file rồi merge thay vì ghi đè.
3. FULL SOURCE là bản gộp toàn bộ mã nguồn từ ZIP gốc (bỏ log .aistudio), để đối chiếu/AI Studio.
   Không dùng bản full để ghi đè toàn bộ repo đang có cấu hình ký riêng.
4. GitHub Actions > NextGen Engine - verify > Run workflow. Xem unit tests/lint.
   Workflow build APK cũ vẫn dùng khóa ký cũ. Chỉ build debug sau khi compile sửa xong.
5. Nếu cài đè báo signature mismatch, dừng, kiểm tra keystore. Không gỡ bản đang dùng
   để tránh mất cài đặt/vault/favorites. Dữ liệu thử dùng file sao chép, không dùng dữ liệu thật.

## Quyền mới
QUERY_ALL_PACKAGES cho danh sách ứng dụng, REQUEST_DELETE_PACKAGES để mở trình gỡ
cài đặt hệ thống, PACKAGE_USAGE_STATS cho quyền Usage Access do người dùng cấp tùy chọn.
Không lấy usage từ mạng. Không gửi danh sách app, quyền hay danh mục file ra ngoài.
QUERY_ALL_PACKAGES và các quyền rộng cần đánh giá chính sách nếu phát hành Google Play.
Foreground service dataSync phải tuân thủ giới hạn Android hiện hành, không hứa chạy
sau force stop hoặc khi hệ thống thu hồi quyền. Không thêm quyền root/Accessibility.

## Kết quả kiểm tra lúc đóng gói
Đã đối chiếu các đường dẫn với nguồn gốc, kiểm tra cấu trúc ZIP và XML/YAML.
Lệnh thử: bash gradlew :app:compileDebugKotlin :app:testDebugUnitTest --no-daemon --stacktrace
Kết quả: java.net.SocketException: Network is unreachable trong Gradle wrapper lúc tải
distribution 9.3.1, chưa vào bước compile Kotlin. Thiết bị OPPO/MIUI không kết nối trực tiếp.
Cần AI Studio/CI sửa lỗi build nếu có, không đánh dấu PASS nếu chưa chạy.
