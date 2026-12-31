# NextGen 2.9 — Notification Live Glass: Transparency 1 / Blur 8

- Độ trong suốt 1/10 = 10%, opacity trắng 90% (alpha 0.90).
- Blur 8/10 = 14dp trên live backdrop Android 12+ (canvas phần cứng hỗ trợ).
- Android 11 trở xuống: fallback làm mờ wallpaper mức 8, tổng opacity 90%; tint trắng 85%, phần wallpaper đóng góp 5% để giữ cách phối lớp cũ; không làm mờ trực tiếp chữ/tệp phía sau. Nếu không có wallpaper, dùng nền trắng alpha 0.90.
- Giữ nguyên thuật toán live backdrop, kích thước, chữ, nút, animation, thành phần UI khác và Media Delete Compatibility Patch.
- Cập nhật unit test kỳ vọng alpha/blur/bán kính. Đã kiểm tra tĩnh, công thức opacity, CRC ZIP; chưa build hoặc thử trên điện thoại.
- Áp dụng trên NextGen 2.9 đã có Notification UI Live Glass patch (40% / Blur 4): ghi đè các tệp theo đường dẫn trong ZIP, build APK như trước. Không thay thế bản vá xóa ảnh.
