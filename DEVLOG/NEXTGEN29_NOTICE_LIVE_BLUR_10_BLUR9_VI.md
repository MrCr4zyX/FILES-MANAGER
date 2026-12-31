# NextGen 2.9 — Notification Live Glass: Transparency 1 / Blur 9
- Độ trong suốt 10%, alpha 0.90; tăng Blur từ 8/10 lên 9/10, bán kính live blur 15.75dp trên Android 12+ khi hỗ trợ.
- Android 11 trở xuống: fallback wallpaper Blur 9; tint và tổng opacity không đổi. Không làm mờ trực tiếp nội dung phía sau.
- Không chỉnh thuật toán live backdrop, UI khác hoặc luồng xử lý tệp.
- Cập nhật unit test tham số; kiểm tra tĩnh và ZIP, chưa build Android.
- Áp dụng trên NextGen 2.9 đã có Live Glass patch; chép đè các file.
