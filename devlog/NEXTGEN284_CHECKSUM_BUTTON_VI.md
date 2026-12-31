# NextGen 2.8.4 — Tinh chỉnh nút kiểm tra mã băm

- Giữ biểu tượng vân tay 18dp trên nút, khoảng cách 4dp, đệm ngang 8dp.
- Nhãn: Tính mã MD5/SHA. Tiêu đề và kết quả vẫn ghi rõ MD5 / SHA-256.
- Căn giữa biểu tượng và chữ, ưu tiên một hàng, tự tăng chiều cao khi cỡ chữ lớn hoặc màn hẹp.
- Giữ nguyên thuật toán MD5/SHA-256, copy, đối chiếu, các chức năng và thay đổi 2.8.3.
- Cập nhật test kiểm tra biểu tượng đứng cạnh nhãn, nhãn một dòng ở 240dp/font mặc định, không tràn ở 216dp/font 130%. Kiểm thử Android chưa chạy do môi trường không tải được Gradle 9.3.1.
- Patch: giải nén chép đè vào source 2.8.3. Full source là gói thay thế toàn bộ, chỉ chọn một gói.
