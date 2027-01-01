# Pro Files NextGen 2.9 — Delete Manager 4.0

Ngày: 01/01/2027. Đây là bản vá mã nguồn, không phải APK đã kiểm thử trên điện thoại.

## Mục đích

Rút ngắn phần xử lý của ứng dụng khi xóa nhiều tệp, hạn chế cấp phát bộ nhớ lặp và làm mới danh sách không cần thiết. Không vô hiệu hóa cảnh báo MIUI. Các log Diagnostic 3.1 đã ghi nhận 14 thao tác vào thùng rác đi qua copy + verify + delete; không chứng minh chính xác nguyên nhân rename thất bại hoặc cảnh báo MIUI.

## Thay đổi

1. SafeFileEngine.VerificationSession dùng tối đa 3 bộ đệm 128 KiB dùng lại trong một thao tác tuần tự (copy/hash và 2 bộ so sánh). Cấp phát lười, không có bộ đệm lớn nếu rename thành công. So sánh khối đầy bằng Arrays.equals, so sánh đúng số byte ở khối cuối. Giữ nguyên SHA-256, fsync, xác minh lại cây/byte trước xóa nguồn, hủy tác vụ và quy tắc không ghi đè stage. Các public wrapper vẫn giữ nguyên chữ ký và thuật toán.
2. FileRepository tái sử dụng phiên trên cả nhóm xóa/Undo. Xóa vĩnh viễn loại yêu cầu đường dẫn trùng, tính đường dẫn gốc một lần/nhóm. Bỏ các lần vô hiệu cache lặp do invalidateSubtree đã vô hiệu thư mục cha; thêm chặn chuyển thư mục gốc vào thùng rác. Không thay đổi thông báo MediaScanner, các stage Diagnostic, tên tệp đích hoặc cấu trúc journal.
3. Chỉ mục SQLite: thêm truy vấn xóa theo phạm vi từ path + '/' đến path + '0' (cận trên loại trừ, BINARY collation), kết hợp path chính xác. Cùng tập kết quả với phép substr cũ trên đường dẫn Android, cho phép dùng unique index trên path. Không dùng wildcard. Root đã incomplete và đã xóa stamp không bị ghi lại; nếu indexer hoàn thành lại thì lần xóa sau vẫn đánh dấu lại. Không đổi schema DB hay version, chỉ thêm DAO/repository method. Những API index khác giữ nguyên.
4. Dọn thùng rác: nếu không đọc được thư mục hoặc còn mục xóa thất bại thì báo lỗi thay vì báo trống/thành công toàn bộ; vẫn giữ journal nếu tệp không xóa được. Invalidate cache ngay cả khi có lỗi hoặc hủy. Không thay đổi hộp xác nhận hiện có.
5. Xóa ở viewer ảnh, Undo và khôi phục danh sách giữ độ sâu trang đang tải như luồng xóa hàng loạt. Không đổi thiết kế hoặc thông số blur/alpha.

## Không thay đổi

- Vị trí thùng rác private context.filesDir/.tepsach_trash, DB recycle_bin_v29.db; không di chuyển dữ liệu đã có, không thay đổi applicationId, signing, target/min SDK hoặc quyền.
- Thứ tự rename → nếu thất bại: copy được SHA-256 xác minh → công bố đích → kiểm tra lại byte/cây → xóa nguồn. Không bỏ lần đọc/xác minh nguyên gốc; không chuyển sang phương pháp xóa vĩnh viễn.
- Khôi phục sau khi mở lại app, Undo, xác nhận dọn trash, MediaStore/SAF/Raw API test riêng của 3.2 Preview và thiết lập Diagnostic 3.1. Thiết lập phương thức thử nghiệm 3.2 vẫn chỉ áp dụng nút thử riêng, không chuyển thao tác xóa bình thường.
- Không làm ứng dụng giả danh ứng dụng tin cậy, không né hoặc tắt cơ chế bảo vệ ảnh Android/MIUI.

## Kiểm tra thực hiện trong môi trường phát triển

- PASS: so khớp và biến đổi mã nguồn cho 4 biến thể đã nhận diện (NextGen 2.9 default/compat, Diagnostic 3.1 default/compat; 3.2 Preview không chạm file trong patch). Đối chiếu bản hiện tại với bản làm việc. Từ chối anchor không nhận diện. Kiểm tra tĩnh tuần tự journal/copy/publish/verify/delete/Undo và giữ nguyên diagnostic/manifest/UI notice. Xem SOURCE_PATCH_TEST_RESULTS.txt.
- PASS: SQLite thực thi câu SQL trích trực tiếp từ DAO; so kết quả với truy vấn cũ cho thư mục cùng tiền tố, Unicode, %, _, nhiều cấp, mục không tồn tại. Kiểm tra trạng thái index root đã incomplete và khi được đánh dấu complete lại.
- PASS: benchmark SQLite in-memory cục bộ 60.000 hàng, 200 lần xóa; khoảng 1,474 giây (cũ) và 0,0022 giây (mới). EXPLAIN từ SCAN sang MULTI-INDEX OR dùng index. Đây chỉ là microbenchmark SQL trên máy phát triển, KHÔNG phải thời gian xóa tệp hay tốc độ Android. Xem SQLITE_TEST_RESULTS.txt.
- Đã thêm 7 ca Robolectric/JUnit API 30: so sánh khối, buffer tái sử dụng và phát hiện sửa byte cuối, cây thư mục thay đổi, trùng yêu cầu/tên và khôi phục, chặn xóa root và dọn trash, thư mục trash không đọc được, phạm vi index có ký tự đặc biệt. CHƯA CHẠY do Gradle wrapper 9.3.1 không tải được (Network is unreachable); chưa biên dịch Kotlin/Room/KSP. Xem ANDROID_BUILD_ATTEMPT.txt.
- PowerShell installer đã rà soát và dùng anchor/backup/SHA-256; môi trường hiện không có PowerShell nên CHƯA chạy CMD/PS1 trực tiếp. Hành vi thay thế anchor được kiểm tra bằng trình kiểm tra nguồn trên máy phát triển.
- Chưa thử thực tế MIUI Android 11, ColorOS hoặc tốc độ xóa video lớn, mất nguồn/unmount. Chưa xác định bản vá làm giảm hay hết cảnh báo ảnh. Không thể cam kết hết cảnh báo.

## Kiểm thử trên điện thoại sau khi build

Dùng dữ liệu thử nghiệm, không dùng ảnh duy nhất cần giữ.
- Xóa ảnh Camera/Screenshots và ảnh ngoài DCIM. So cảnh báo và nhật ký Diagnostic (nếu bật). 
- Xóa 50–200 ảnh cùng folder; nhiều file trùng tên ở nhiều folder; thư mục nhiều cấp; thử Undo và khôi phục sau khi thoát/mở lại.
- Xóa video lớn vào thùng rác, kiểm tra dung lượng và hash sau khôi phục; so thời gian với bản cũ cùng bộ dữ liệu.
- Xóa vĩnh viễn, dọn thùng rác với hộp xác nhận; kiểm tra còn dữ liệu khi xóa thất bại.
- Kiểm tra không giật/reset độ sâu danh sách khi xóa, khôi phục, cuộn sang trang tiếp theo.

## Giới hạn và hướng kế tiếp

Giữ thùng rác private vì đổi sang vùng external theo từng volume cần thiết kế quyền, khả năng nhìn thấy dữ liệu, kiểm tra mất thẻ nhớ, di chuyển journal và rollback. Không tự động đổi vị trí chỉ nhằm né MIUI. Luồng copy qua hai vùng lưu trữ vẫn phải đọc/ghi/xác minh dữ liệu đầy đủ; video lớn vẫn tốn thời gian theo tốc độ bộ nhớ. Đo thực tế trước khi cân nhắc thay đổi kiến trúc.
