# Pro Files NextGen 2.8.1 — APK Catalog Hotfix
Nền: 2.8 Advanced Installer. Lý do: tab "Tệp APK" đọc MediaStore Files, tạo FileItem từ DATA/DISPLAY_NAME/SIZE mà không xác nhận File.isFile(). Android có thể giữ row sau xóa/move; làm mới vẫn trả row cũ và icon cache làm nó trông như APK còn tồn tại. Đây không phải danh sách ứng dụng đã cài; xóa APK không gỡ app.
 
## Sửa
- Dùng LivePackageCatalog.accept cho APK/APKS/XAPK/APKM/AAB khi đọc MediaStore, bỏ row path rỗng/không tồn tại/không đọc được/thư mục/ẩn theo cài đặt/trùng path. Kiểm tra trước khi tính giới hạn 800 kết quả; row lỗi không chiếm slot. Lấy metadata thật từ filesystem, sắp xếp lại. Nếu tất cả row không hợp lệ -> fallback quét filesystem như trước.
- Bộ đếm APK trang chủ và tổng dung lượng APK ở phân tích lưu trữ sử dụng cùng bộ kiểm tra, không đếm row đã xóa, không tin SIZE cũ. Làm mới tab APK cũng cập nhật số đếm. Không đổi query danh mục ảnh, video, audio, tài liệu.
- Sau batch delete/move vào thùng rác, loại ngay các path thực sự đã biến mất khỏi tab APK; chỉ xóa favorites/recent cho những path đã mất. Reload theo luồng hiện có. Tìm kiếm Room có row APK đã biến mất -> fallback quét trực tiếp. Cache icon kiểm tra file thật trước khi trả icon cached ở IO.
- MediaMutationSync thông báo scanner best-effort cho gói ứng dụng public sau xóa/move/đổi tên/copy, không quét Kho cá nhân, .nomedia, thư mục ẩn hay Android/data/obb. API isPublicMediaPath giữ nguyên, không sửa luồng chia sẻ ảnh. Không cưỡng ép xóa row MediaStore (tránh xóa nhầm file mới cùng đường dẫn).
- Không đổi Advanced Installer, SQLite directory, Drive, SDK, Gradle, applicationId, signing. Nếu MediaStore còn row cũ ở hệ điều hành, Pro Files không hiển thị row đó. Không đảm bảo tìm mọi gói chưa được MediaStore index; fallback khi không có kết quả hợp lệ vẫn hoạt động.
 
## Kiểm tra
- Host Java: VerifyLivePackageCatalog PASS với file thật: row stale, thư mục tên APK, ẩn, trùng, xóa, tạo lại cùng tên, 5 extension.
- VerifyPackageEngine PASS; SQLite 50.005 tên / 6 tổ hợp PASS; XML/YAML/TOML parse PASS.
- Gradle 9.3.1 vẫn Network is unreachable, chưa biên dịch Kotlin/Android và chưa kiểm thử thiết bị. Workflow CI chạy thêm test host ở bước verify.
- Android regression: từ App Manager > Tệp APK, chọn APK/APKS/XAPK -> xóa vào thùng rác hoặc vĩnh viễn, kiểm tra hàng biến mất và đếm giảm; bấm làm mới, rời và mở tab, force-stop mở lại; xóa qua app ngoài rồi refresh; tạo lại cùng tên, kiểm tra không bị lọc nhầm; xóa bản sao APK không gỡ ứng dụng đã cài. Test ColorOS 16/MIUI 11.
 
## Cập nhật
- PATCH: chép đè toàn bộ nội dung patch vào root dự án **2.8**. Không xóa file cũ, không cần đổi cấu hình.
- FULL SOURCE: chép đè toàn bộ nội dung vào root dự án, giữ .git/.env/keystore.
- GitHub Actions: NextGen Engine - verify, rồi Build Pro Files Android APK.
