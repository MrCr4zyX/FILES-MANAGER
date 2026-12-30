# NextGen 2.8.2 — Sửa màn hình Xem trên PC

Nền mã nguồn: NextGen 2.8.1 APK Catalog Fix.

- Địa chỉ FTP/Web có hàng riêng, tự xuống dòng, không bị nút Sao chép/Chia sẻ chiếm chỗ. Giữ nguyên chuỗi URL thực tế trong thao tác sao chép và chia sẻ.
- Tiêu đề mã QR và bộ chọn Web/FTP tách thành hai hàng; URL dưới mã QR tự xuống dòng.
- Hai nút bật/tắt máy chủ và mở cài đặt dùng chiều cao tối thiểu thay vì cố định. Nhãn cài đặt giữ đầy đủ nội dung, tự giãn khi font lớn.
- Đường dẫn thư mục chia sẻ và thông tin từng mục cài đặt được xuống dòng; danh sách chọn thư mục gốc có thể cuộn.
- Không thay đổi máy chủ FTP/Web, cấu hình cổng, quyền, xác thực, APK Catalog, Gradle hoặc applicationId.

## Cách áp dụng

Giải nén patch đè đúng thư mục gốc của source 2.8.1; hoặc dùng full source 2.8.2. Không cần dùng cả hai. Giữ nguyên cấu hình ký ứng dụng và thông tin riêng của dự án.

## Kiểm thử

Thêm ViewOnPcUiRegressionTest: chiều rộng 280dp, font 130%, URL dài; kiểm tra TextLayoutResult.hasVisualOverflow, nút copy/share, lựa chọn QR Web/FTP và mở cài đặt cổng.
Chạy trên Android thật/emulator: ./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.ViewOnPcUiRegressionTest

Chưa chạy kiểm thử Android hoặc render thiết bị vì môi trường hiện tại không tải được Gradle 9.3.1. Nên kiểm tra thêm trên OPPO/ColorOS và MIUI thực tế.
