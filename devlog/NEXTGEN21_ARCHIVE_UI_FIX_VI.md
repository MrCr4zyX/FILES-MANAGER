# Pro Files — NextGen 2.1 Archive UI Fix
Bản vá gia tăng dành cho NextGen 2.1 All-in-One.

## Thay đổi
- Trình xem tệp nén: đưa hai nút giải nén thành hai hàng toàn chiều rộng. Tên tệp có thêm không gian riêng; không giới hạn một dòng đối với nhãn nút.
- Chọn đúng một tệp nén được nhận diện (ZIP/JAR/RAR/7Z/TAR/GZ/TGZ) có quyền đọc: thanh công cụ xuất hiện Giải nén thay vị trí Đổi tên. Đổi tên vẫn có trong Thêm.
- Thêm > Giải nén đến… (Extract to) cũng mở cùng hộp thoại. Chọn thư mục đích bằng nút Lên/Về vị trí tệp và các thư mục con. Mặc định tạo thư mục riêng mang tên tệp nén; bỏ chọn để giải nén trực tiếp tại thư mục đích. Có thể đổi tên thư mục riêng, nhập mật khẩu tùy chọn cho ZIP/JAR/RAR/7Z.
- Dùng engine giải nén hiện có (không đổi thư viện hay Gradle); kiểm tra quyền, vùng lưu trữ và không cho đi qua ranh giới Kho riêng bằng hộp chọn đích mới. Không chọn đồng thời nhiều tệp nén. XAPK/APK không được thêm vào các định dạng giải nén tại đây.
- Thông báo tiến trình ngay khi bắt đầu; làm mới danh sách sau thao tác. Xử lý tên thư mục mặc định .tar.gz.

## Cài đặt
Giải nén ZIP vá. Chép đè/gộp thư mục app vào thư mục gốc của repository **đã áp dụng NextGen 2.1**. Không xóa toàn bộ app. Không cần thay app/build.gradle.kts. Sau đó commit, push và build debug bằng GitHub Actions.

## Kiểm thử
1. Chọn một ZIP trong Download: thấy Giải nén ở thanh dưới và mục Đổi tên ở Thêm.
2. Mở ZIP: hai nút hiển thị đầy đủ ở cỡ chữ mặc định và cỡ chữ lớn.
3. Giải nén ra thư mục riêng mặc định, sau đó thử tên tùy chỉnh và thư mục Documents (nếu có quyền).
4. Bỏ chọn Tạo thư mục riêng: xác nhận tệp nằm tại thư mục đang chọn. Thử trùng tên, thử hủy.
5. Thử ZIP thường, ZIP mật khẩu, RAR, 7Z, TAR.GZ; thử mật khẩu sai; chọn file thường/2 file để xác nhận không hiện nút Giải nén.
6. Kiểm tra Kho riêng, thẻ nhớ, quyền đọc/ghi, và việc cập nhật danh sách sau giải nén.
7. Kiểm tra lựa chọn một số mục bên trong ZIP vẫn giải nén được.

## Giới hạn
- Chưa biên dịch APK/chạy unit test do môi trường không tải được Gradle 9.3.1 (Network is unreachable). Có bổ sung ArchiveDestinationPolicyTest nhưng chưa chạy.
- Chưa kiểm thử thực tế trên OPPO ColorOS 16. Các định dạng và khả năng giải mã phụ thuộc engine NextGen 2.1; không cam kết mọi biến thể RAR/7Z.
- Chọn đích cục bộ trong phạm vi root của tab/nguồn, không qua ranh giới Kho riêng, không cung cấp trình chọn đích Google Drive hay giải nén hàng loạt. Nếu thư mục đích bao chứa Kho riêng, cần chọn thư mục con hợp lệ.
- Bản vá không xử lý đệm video Drive, không thay đổi cơ chế chia sẻ MediaStore.
