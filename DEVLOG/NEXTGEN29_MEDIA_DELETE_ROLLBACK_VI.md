# NextGen 2.9 — Hoàn tác Media Delete Compatibility
- Người dùng xác nhận Android 11 vẫn cảnh báo sau khi cài APK có bản thử nghiệm.
- Khôi phục đúng byte 2 file sản phẩm FileRepository.kt và MediaMutationSync.kt từ snapshot trước Media Delete Compatibility trên NextGen 2.9; không hạ cấp cả ứng dụng xuống 2.0.
- Trả về luồng MediaMutationSync.notify cũ; bỏ tiền kiểm tra MediaStore thử nghiệm và hai kiểm tra hậu điều kiện được thêm riêng trong bản thử nghiệm. Giữ Safe File Engine 2.9, xác minh bản sao, mutex, journal, Undo, vị trí thùng rác, quyền hệ thống, giao diện.
- Thay thế test MediaRemovalCompatibilityTest.kt bằng kiểm tra loại trừ ảnh riêng tư trong thùng rác để không còn tham chiếu hàm removalScanPaths đã bị hoàn tác.
- Chỉ áp dụng nếu muốn hoàn tác bản thử nghiệm trên mã nguồn 2.9. Backup source, đối chiếu trước ghi đè nếu có sửa riêng. Không xóa dữ liệu ứng dụng; không dùng bản vá này để hạ phiên bản APK.
- Kiểm tra tĩnh: source rollback trùng byte snapshot trước bản vá, không còn hàm thử nghiệm. Bảo toàn lời gọi SafeFileEngine. Kiểm tra ZIP CRC và nội dung. Chưa build hoặc kiểm thử máy thật.
- Cảnh báo còn xuất hiện không chứng minh mọi cơ chế NextGen 2.0 vô can; nguyên nhân MIUI chưa xác định. Hoàn tác chỉ loại bỏ thay đổi không mang lại hiệu quả quan sát được, không phải bản sửa lỗi MIUI.
