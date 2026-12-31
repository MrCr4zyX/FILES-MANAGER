# Pro Files NextGen 2.9 — Media Delete Compatibility (31/12/2026)

## Kết luận rà soát mã nguồn
- Nguồn trước NextGen: file-manager-dec-29-2026-11-10-26-pm.zip, thư mục inspect/; đối chiếu byte của FileRepository.kt, MediaStoreSync.kt và app/build.gradle.kts với ZIP gốc đều trùng. Các snapshot pro-upgrade/ và stage36-ui-base/ cho thấy luồng xóa cũ vẫn còn ở Stage 3–6.
- NextGen 2.1, 2.5, 2.6, 2.8.5: FileRepository thêm MediaMutationSync.capture trước xóa và MediaMutationSync.notify sau xóa/chuyển vào trash. notify gọi MediaScannerConnection.scanFile ngay cả cho đường dẫn đã không còn tồn tại.
- NextGen 2.9: tiếp tục luồng scan đường dẫn cũ, đồng thời bổ sung SafeFileEngine, mutex, trashJournal, undo. Trash vẫn ở context.filesDir/.tepsach_trash như bản cũ; renameTo ưu tiên, fallback copy rồi deleteRecursively đã có từ trước 2.0. Nay fallback xác minh SHA-256/cây dữ liệu trước xóa.
- targetSdk = 37 ở cả hai snapshot đối chiếu; không thấy thay đổi ở biến này.
- MediaStoreSync.kt chủ yếu xử lý chia sẻ và tải xuống, không phải luồng trực tiếp phát sinh xóa; không chỉnh sửa file này.
- Nghi phạm hồi quy mạnh nhất: lượt yêu cầu MediaScanner xử lý lại đường dẫn ảnh đã biến mất, xuất hiện từ 2.1, có thể trùng với cập nhật của hệ thống. Không có logcat MIUI hoặc thiết bị nên không chứng minh được đây là nguyên nhân duy nhất; thao tác xóa vật lý hoặc rename qua ROM có thể tự kích hoạt cảnh báo.

## Bản vá thử nghiệm
- FileRepository.kt: chỉ thay 2 điểm gọi tại moveToTrash và deleteFilesPermanently bằng notifyRemoval, kiểm tra nguồn thực sự không tồn tại trước khi báo thành công; không thay đổi thuật toán sao chép, journal, undo, mutex, vị trí trash, cơ chế xác nhận hoặc quyền.
- MediaMutationSync.kt: trước khi quét lại ảnh/video đã mất trên Android 11+ có quyền quản lý toàn bộ tệp, truy vấn MediaStore.Files theo DATA exact path (absolute/canonical). Nếu không còn bản ghi nhìn thấy, bỏ lượt scan dư. Nếu bản ghi còn tồn tại, truy vấn lỗi/null, đường dẫn không xác định hoặc tệp xuất hiện lại thì giữ luồng quét cũ. Android cũ hoặc không có quyền đầy đủ: giữ luồng cũ. Audio/APK và luồng thêm, đổi tên, sao chép, di chuyển thông thường không đổi.
- Batch tối đa 128 đường dẫn, tối đa 256 alias truy vấn SQL tham số hóa; giới hạn capture/notify cũ vẫn là 2048. Log PROFilesMedia chỉ ghi số lượng ứng viên, scan và số bỏ qua (không thêm đường dẫn ảnh vào log).
- Không dùng API riêng Xiaomi, không tắt tính năng bảo vệ, không gọi ContentResolver.delete/update, không thay đổi manifest/API level. MediaStore có thể vẫn còn record do khả năng hiển thị của ROM; đây là bản giảm quét dư chứ không phải bảo đảm không xuất hiện cảnh báo.

## Cài đặt
1. Backup mã nguồn và chỉ dùng ảnh thử. Giải nén ZIP vào root dự án NextGen 2.9 Stability (kể cả nếu đã áp dụng patch Notification UI 40/Blur4).
2. Ghi đè 2 file Kotlin cùng đường dẫn, thêm 1 test và DEVLOG. Không ghi đè các tệp UI hay build.
3. Build APK trên GitHub như trước. Có thể chạy :app:testDebugUnitTest với --tests com.example.MediaRemovalCompatibilityTest và --tests com.example.NextGen29SafetyTest.

## Kiểm thử
- PASS: static assertions xác nhận đúng hai call site, diff giới hạn, MediaStore read-only, fallback, giới hạn truy vấn, giữ nguyên lời gọi SafeFileEngine, kiểm tra hồi quy ở snapshot cũ / 2.1.
- Thêm 4 unit test: row đã hết và còn sót, lookup lỗi/null, alias lỗi/tệp xuất hiện lại, batch giới hạn và tệp không phải ảnh/video.
- BLOCKED: Gradle Wrapper không tải được gradle-9.3.1-bin.zip (Network is unreachable). Chưa biên dịch Kotlin/APK, chưa chạy 4 unit test và bộ test an toàn 2.9. Chưa kiểm thử thiết bị MIUI hoặc ColorOS.

## Checklist kiểm thử máy thật (chưa chạy)
- Dùng ảnh JPG/PNG test từ DCIM, Pictures, Download; xóa từng ảnh và nhóm (thử từ thư mục, danh mục ảnh, preview), xóa vĩnh viễn, chuyển vào Thùng rác, Undo/khôi phục sau restart, dọn Thùng rác.
- Kiểm tra cảnh báo bảo vệ ảnh MIUI, danh sách Gallery, tồn tại file gốc và bản trash, nội dung ảnh khôi phục. Không tắt bảo vệ ảnh hệ thống.
- Kiểm tra video, audio, APK, PDF, thư mục, và ảnh tải từ Drive trên MIUI Android 11 + ColorOS. Không xóa dữ liệu thật.
- Logcat lọc PROFilesMedia: dòng [MUTATION] removal candidates=..., scan=..., already reconciled=... cho biết số yêu cầu scanner. Nếu scan=0 mà vẫn có cảnh báo, cần phân tích thao tác raw delete/rename của MIUI; nếu scan>0, bản ghi có thể còn tồn tại hoặc query không xác định được. Không bỏ qua sự xác nhận cần thiết từ ROM.
- Nếu vẫn lỗi, thu logcat (lọc dữ liệu nhạy cảm), xác định xóa vĩnh viễn hay trash, cùng phiên bản Android/MIUI trước khi cân nhắc tích hợp luồng MediaStore có xác nhận của hệ thống. Không thay đổi loại trash hoặc phương thức xóa khi chưa có bằng chứng.
