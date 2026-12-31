# NextGen 2.9 — Media Delete Diagnostic Engine 3.1
Ngày 31/12/2026.

## Mục tiêu
MIUI Android 11 xóa ảnh DCIM/Camera và DCIM/Screenshots thành công nhưng hiện cảnh báo bảo vệ ảnh. ADB có thể kết nối, getprop Android=11 nhưng logcat -b main/-b all và -g thất bại. Không can thiệp ROM hoặc quyền bảo mật; ghi nhật ký riêng của app.

## Thay đổi
- FileRepository: thêm dấu mốc vào moveToTrash và deleteFilesPermanently. Không thay lệnh renameTo, copyVerified, verifySameTree, publishNew, deleteRecursively, journal, index, cache, Undo, mutex hoặc xử lý lỗi hiện tại. Không thay cách restoreTrashPaths/emptyTrash hoạt động; hai luồng này chưa có trace riêng.
- MediaMutationSync: giữ API 2 tham số; thêm overload nội bộ truyền trace, ghi mốc scanner và số lượng. Không đổi cách capture/truy vấn/selection, batch, callback null hoặc nhánh notifyRemoval hiện có; bản rollback vẫn chạy notify bình thường.
- MediaDeleteDiagnostics: mặc định tắt khi tiến trình bắt đầu; không có I/O nhật ký hoặc phân loại đường dẫn khi tắt. Khi bật, đồng bộ ghi trên luồng IO đang thực hiện xóa. Log tối đa hai file 128 KiB trong filesDir/diagnostic31; rotate khi đầy, loại bản cũ nhất. Một khóa serial hóa ghi, snapshot export, clear; clear hoặc tắt làm mất hiệu lực trace cũ. Lỗi ghi log thông thường bị cô lập, không đổi kết quả xóa. Log có thể thiếu khi lỗi I/O/tiến trình bị kill, không đồng bộ fsync từng dòng. Không đo được độ trễ ghi.
- Log gồm utcMs, process start/session, ID thao tác, elapsedMs, operation, region, stage, captured/eligible/scan count; API, target SDK, trạng thái quyền All files access. Không có tên tệp/đường dẫn/URI/token/nội dung ảnh/chi tiết exception; chỉ phân loại theo các thành phần thư mục DCIM_CAMERA, DCIM_SCREENSHOTS, DCIM_OTHER, PICTURES, DOWNLOAD và OTHER. Nhóm thư mục là heuristic, không chứng minh vị trí canonical của file.
- MediaDeleteDiagnosticSettings: thêm công tắc, trạng thái dung lượng và lỗi, xuất TXT bằng ActivityResultContracts.CreateDocument, xóa log có xác nhận. Export snapshot có giới hạn, ghi vào URI người dùng chọn; không dùng quyền mới, không upload. Nút xuất không bật khi log rỗng. Ghi log vẫn giữ dữ liệu khi tắt, log lưu đến khi xóa/rotate/gỡ app. Xuất ra ngoài thì bản export phải xóa riêng.
- Mốc SCAN_BEGIN, SCAN_SUBMITTED/FAILED = lời gọi scanFile; không phải callback hoàn thành. Mốc MEDIA_RECONCILE_COUNTS chỉ có trong biến thể notifyRemoval đang dùng (count=ứng viên eligible, secondaryCount=số cần scan).
- Không đụng Manifest, app signing, build config, Blur, giao diện khác. Không thay đổi xóa ảnh để tránh cảnh báo. Không chẩn đoán các module app ngoài hai luồng xóa trong bản này.

## Cài đặt và hoàn tác
Dùng installer Python nhận dạng anchor; không ghi đè toàn tệp Kotlin của người dùng. Ba tệp hiện có được chỉnh in-place sau preflight, thêm hai module Kotlin và một test. Tự loại bỏ đúng 14 mốc và helper 3.0 đã phát hành nếu có. Giữ backup có hash trong .diagnostic31-backup, không commit backup. Hoàn tác byte-exact nếu source chưa sửa sau khi patch (kể cả phục hồi trace 3.0 nếu có trước đó). Nếu thay đổi anchor khác, từ chối toàn bộ trên preflight. Nếu process bị ngắt trong lúc ghi nhiều tệp, kiểm tra backup thủ công trước khi build.
Môi trường workspace lưu snapshot NextGen 2.9 có notifyRemoval và ZIP rollback; nguồn production người dùng chưa thể xác minh byte hiện tại.

## Kiểm thử
- PASS trên host: Python installer preflight, apply/remove byte-exact, từ chối cài lại, từ chối hoàn tác khi có sửa riêng, từ chối anchor không nhận dạng. Đã chạy trên 2.9 notifyRemoval, CRLF, rollback ZIP, rollback + 3.0, notifyRemoval + 3.0.
- PASS review diff repository/MediaMutationSync/Settings: chỉ dấu mốc, overload và chèn mục; các thuật toán hiện có giữ nguyên. ZIP kiểm tra CRC khi đóng gói.
- Thêm 3 test Robolectric API 30: tắt không ghi, phân loại và không lộ tên/path, clear vô hiệu trace cũ, rotation giới hạn 256 KiB.
- BLOCKED: đã thử Gradle :app:testDebugUnitTest --tests com.example.MediaDeleteDiagnosticsTest --no-daemon trên source copy. Wrapper không tải được gradle-9.3.1-bin.zip (Network is unreachable). Chưa biên dịch APK/Kotlin và chưa chạy Robolectric. Chưa xác nhận UI/SAF trên MIUI, thời gian ghi log hoặc kết quả popup. Không có thiết bị thật trong môi trường.
- Kiểm thử thiết bị đề nghị: bật/tắt; log vẫn còn sau restart nhưng công tắc tắt; export TXT và cancel; clear xác nhận; xóa ảnh test DCIM Camera/Screenshots, Pictures theo hai loại thao tác, xem log và Gallery/Undo; test copy/move/rename/restore/emptyTrash như bình thường. Không xóa ảnh thật.

## Giới hạn
Không đọc được nhật ký nội bộ của Security Center; không ghi thời điểm popup của ROM tự động. Mốc tương quan hỗ trợ khoanh vùng, không chứng minh nguyên nhân. Chưa fix cảnh báo.
