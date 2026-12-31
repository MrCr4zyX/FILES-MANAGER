# Pro Files NextGen 2.9 — mức trong suốt 2 / Blur 10
- White tint 90% → 80%; phần nguồn đã làm mờ nhìn thấy tăng từ 10% → 20%. Không hạ opacity của toàn bộ card.
- Giữ Blur 10/10, bán kính live 25dp trên Android 12+; nền capture opaque, fallback khi chưa sẵn sàng là trắng kín.
- Android 11: chỉ làm mờ wallpaper (nếu có), nếu không thì nền trắng kín; không blur trực tiếp nội dung app trên API 30.
- Dựa trên bản Notice Blur10 No Text Bleed; 2 tệp cập nhật tham số/test, 2 tệp UI còn lại giữ nguyên byte để ZIP dùng được cả sau bản Smooth UI hoặc Blur10.
- Không đổi thuật toán xóa, thùng rác, Undo, các UI khác.
- PASS: đối chiếu diff, kiểm tra các hằng số, test assertion, giữ nguyên nền opaque, ZIP CRC; chưa biên dịch Kotlin/APK, chưa chạy unit test hoặc thử trên máy thật.
- Giải nén vào root dự án NextGen 2.9 sau Smooth UI patch. Nếu source đã sửa thêm các file UI này, merge thay vì ghi đè.
