# Pro Files — Media Delete Compatibility Engine 3.0: Audit & Diagnostic
Ngày 31/12/2026. Trạng thái: CHẨN ĐOÁN, CHƯA TRIỂN KHAI ENGINE XÓA MỚI.

## 1. Hiện tượng và nguồn
Người dùng xác nhận MIUI Android 11: xóa ảnh trong DCIM/Camera, DCIM/Screenshots thành công nhưng hiện cảnh báo bảo vệ ảnh; ngoài DCIM không bị; ứng dụng quản lý tệp khác xóa ảnh tại DCIM không cảnh báo. Bản trước NextGen 2.0 theo người dùng không hiện. Bản vá thử giảm scan không giải quyết được hiện tượng; đã có rollback. Chưa biết ca thử từng loại thao tác (xóa vĩnh viễn hay chuyển Thùng rác) và chưa có logcat, APK cũ/mới hay chứng thư APK thực tế để xác minh.

Nguồn đọc tại workspace:
- upload/file-manager-dec-29-2026-11-10-26-pm.zip → inspect/: byte của FileRepository.kt, AndroidManifest.xml, app/build.gradle.kts khớp ZIP gốc; kiểm tra thêm stage36-ui-base và nextgen21.
- nextgen29/: snapshot đã có thử nghiệm notifyRemoval và các bản vá khác; miui-patch-baseline/FileRepository.kt và ZIP rollback là baseline nguyên bản trước thử nghiệm.
- upload/FILES-MANAGER.zip: snapshot cũ hơn triển khai restoreTrashPaths mới, không dùng làm đích bản vá.
- upload/zEX Duyệt Tập Tin_1.zip → exinspect/: mã Java JADX bị làm rối, không phải source build được, EX 1.6.0.4/versionCode 48. Không giả định đây đúng APK mà người dùng đã thử.

## 2. So sánh xóa và MediaStore
| Hạng mục | Trước NextGen | NextGen 2.9 | EX (JADX) |
|---|---|---|---|
| Xóa vĩnh viễn | File.deleteRecursively | SafeFileEngine.validateTree rồi deleteRecursively, cập nhật index/cache; thử nghiệm mới thêm hậu kiểm tồn tại | Chưa truy vết được đầy đủ route UI ↔ backend local để khẳng định |
| Thùng rác | renameTo, thất bại thì copyTo/copyRecursively rồi deleteRecursively | renameTo, fallback stage/copyVerified/publishNew/verifySameTree rồi deleteRecursively; mutex, journal, Undo | Chưa xác minh đường đi và trạng thái bật/tắt thùng rác trên thiết bị |
| Vị trí trash | context.filesDir/.tepsach_trash | Không đổi | Chưa xác minh |
| Đồng bộ sau xóa | Không MediaMutationSync ở hai route xóa | Từ 2.1 capture rồi notify (scan đường dẫn cũ); patch thử nghiệm 2.9 notifyRemoval truy vấn read-only rồi scan nếu chưa rõ | kw5 có nhánh xóa metadata cũ nhưng guard API 30+; w/x có scan đường dẫn, không chứng minh chúng được gọi sau xóa ảnh local |
| Quyền rộng | MANAGE_EXTERNAL_STORAGE | Không đổi | MANAGE_EXTERNAL_STORAGE; thêm WRITE_EXTERNAL_STORAGE/WRITE_MEDIA_STORAGE trong manifest |
| Target SDK | 37 | 37 | 35 |

Bằng chứng EX: exinspect/sources/ace/kw5.java (MediaStoreFileSystem):
- A/B/C/z: guard K() trước thao tác delete MediaStore; K() ở khoảng dòng 699 trả true nếu SDK_INT >= 30. C còn kiểm tra file không tồn tại trước khi dọn metadata. D là helper dọn ID được C gọi.
- w/x: ở API 30+ có MediaScannerConnection.scanFile; x khoảng 912. Không đủ bằng chứng call site sau xóa ảnh từ UI. Không có kết quả tìm createDeleteRequest/createTrashRequest/RecoverableSecurityException trong cây Java hiện có (không loại trừ mã native hoặc thiếu decompile).
- Vì vậy không áp dụng ContentResolver.delete hàng loạt bằng _data như một cách bắt chước EX; có nguy cơ tác động nhầm ảnh vừa được tạo lại và không chứng minh được tương thích.

Bằng chứng Pro Files:
- inspect/.../FileRepository.kt: moveToTrash khoảng 1253, deleteFilesPermanently 1307.
- nextgen21/.../FileRepository.kt: capture/notify khoảng 1266–1326.
- nextgen29/.../FileRepository.kt: moveToTrash 1369, restoreTrashPaths 1426, deleteFilesPermanently 1471 (snapshot thử nghiệm); MediaMutationSync.kt xử lý scan, MediaStoreSync.kt chủ yếu chia sẻ/tải về; SafeFileEngine.kt kiểm tra alias, cây thư mục, SHA-256 bản copy và xác minh lại nguồn/đích.
- FileManagerViewModel.kt gọi cả hai route từ delete đơn và nhóm. Không thay viewmodel hoặc UI.

## 3. Danh tính và quyền
Cả hai Pro Files: applicationId com.aistudio.tepsach.vqmrkx; namespace com.example; target 37, min 24; cấu hình mặc định versionCode 1, versionName 1.0. GitHub workflow có thể gán versionCode thực tế khi build. Cấu hình ký giống nhau ở snapshot, nhưng đó không chứng minh APK thực tế dùng cùng chứng thư. .github/workflows/build-ProFiles-apk.yml có nhánh release secret hoặc debug keystore cố định; cần so SHA-256 chứng thư bằng apksigner trên APK thực tế. Không đọc/đóng gói secret hoặc khóa riêng.
- EX package com.ace.ex.file.manager, target 35, min 23. Khác package/target và có khai báo quyền bổ sung, không chứng minh quyền thực tế được cấp hoặc MIUI tin cậy vì lý do đó.
- NextGen 2.9 thêm QUERY_ALL_PACKAGES, REQUEST_DELETE_PACKAGES, REQUEST_INSTALL_PACKAGES, PACKAGE_USAGE_STATS do App Manager. REQUEST_DELETE_PACKAGES liên quan gỡ ứng dụng, không phải xóa ảnh. Không có bằng chứng quyền mới làm MIUI cảnh báo.
- Android 11: WRITE_EXTERNAL_STORAGE/WRITE_MEDIA_STORAGE không cấp thêm quyền cho app target 30+. MANAGE_EXTERNAL_STORAGE là quyền truy cập tệp rộng, không phải bảo đảm MIUI bỏ qua cảnh báo. MANAGE_MEDIA là Android 12+ nên không giải quyết ca Android 11.
- Nếu cập nhật đè APK thành công, danh tính package/chữ ký phải tương thích theo quy tắc Android; vẫn cần kiểm chứng cặp APK. Không đổi applicationId, không giả mạo EX, không gỡ app để thử vì thùng rác nội bộ có thể mất.

## 4. Kết luận và hướng thiết kế Engine 3.0
Chưa đủ chứng cứ xác định chính xác nguyên nhân. Vị trí DCIM + khác biệt app làm tăng nghi vấn chính sách bảo vệ ảnh của ROM đối với hành vi/ứng dụng; không xác nhận danh sách tin cậy hay thuật toán MIUI nội bộ. Lượt scan sau xóa là khác biệt có thật, nhưng bản giảm scan thất bại không loại trừ hoàn toàn vì còn fallback scan. Tác động vật lý rename/delete xảy ra trước scan. Không cần rollback SafeFileEngine hay toàn bộ NextGen.

Sau khi có số liệu: có thể cân nhắc route MediaStore chính thức (API 30+) có sự đồng ý hệ thống, xác minh URI từng ảnh và xử lý hủy/lỗi, không tự chuyển sang raw delete nếu người dùng từ chối. createDeleteRequest là xóa vĩnh viễn; createTrashRequest là thùng rác hệ thống, có thời hạn, không tương đương .tepsach_trash hiện tại. Không đổi ngữ nghĩa Recycle Bin/Undo khi chưa thiết kế đầy đủ. Chưa triển khai route này hoặc hứa loại bỏ popup MIUI.

## 5. Patch chẩn đoán
tools/apply_media_delete_trace.py thêm 14 điểm đánh dấu và một helper vào FileRepository.kt; chỉ log Android API 30 và khi capture có ít nhất một phần tử. Không log path, tên file, URI, nội dung hay thông tin người dùng; không có query mới, không thay lệnh xóa/scan, không thêm quyền, không đổi giao diện/blur, SafeFileEngine, journal, Undo, cache hoặc index. Không bật/tắt bất kỳ cơ chế bảo vệ ảnh nào. Có độ trễ ghi log nhỏ chưa đo, chỉ dành cho build thử nghiệm.
- TRASH_RENAME_BEGIN/OK, TRASH_COPY_BEGIN/VERIFIED, TRASH_RAW_DELETE_BEGIN/OK, TRASH_REPORTED_OK.
- PERMANENT_RAW_DELETE_BEGIN/RETURNED, PERMANENT_REPORTED_OK.
- TRASH/PERMANENT_MEDIA_NOTIFY_BEGIN/RETURNED. RETURNED không có nghĩa scanner async đã hoàn tất.
- Mốc REPORTED_OK là nhánh app báo thành công, không phải phép kiểm tra độc lập. Trace có thể trống nếu capture không nhận dạng media.

Áp dụng trên NextGen 2.9 stability / rollback / notifyRemoval thử nghiệm: giải nén ZIP vào root dự án rồi:
  python tools/apply_media_delete_trace.py --check
  python tools/apply_media_delete_trace.py
Build bằng CI thường dùng, giữ key ký. Hoàn tác:
  python tools/apply_media_delete_trace.py --remove
Script chỉ ghi FileRepository.kt sau khi toàn bộ anchor xác nhận, có kiểm tra round-trip xóa trace trả đúng byte ban đầu; nếu không nhận dạng source sẽ từ chối. Không ghi đè source độc lập nên không đụng các patch UI.

## 6. Kiểm thử
PASS: kiểm tra đối chiếu byte ba file nguồn cũ; đọc guard EX API 30; kiểm tra manifest, quyền, cấu hình ký và workflow; xác minh round-trip script apply/remove thực tế trên bản 2.9 hiện có, ZIP rollback và miui-patch-baseline, reject apply trùng; từ chối nguồn cũ pre-2.0 và upload FILES-MANAGER không tương thích. Không chỉnh source production trên workspace; chỉ lưu DEVLOG.
BLOCKED: không có adb/thiết bị/Android SDK trong môi trường; lịch sử build Gradle 9.3.1 không tải được do network unreachable. Chưa chạy compile APK/Kotlin hoặc unit/instrumentation test Android, chưa đo FPS, I/O, thời gian ghi log. Có thể gặp lỗi build hoặc khác biệt nguồn thực tế; không xác nhận đã fix.
Checklist: thử bằng ảnh test ở DCIM/Camera, DCIM/Screenshots, Pictures, Download; với từng app thử cùng loại xóa (trash và vĩnh viễn riêng), xóa lẻ/nhóm; ghi cảnh báo, file còn/mất, Gallery, Undo, restore sau restart, SHA-256 ảnh khôi phục, dọn trash có xác nhận. Không dùng ảnh thật. Xác minh PDF, video, audio, APK và thư mục vẫn hoạt động. Không tắt bảo vệ ảnh.

## 7. Tài liệu chính thức
- https://developer.android.com/about/versions/11/privacy/storage
- https://developer.android.com/training/data-storage/shared/media
- https://developer.android.com/reference/android/provider/MediaStore
- https://developer.android.com/google/play/app-updates
