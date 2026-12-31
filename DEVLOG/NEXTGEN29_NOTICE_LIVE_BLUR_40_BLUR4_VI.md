# Pro Files NextGen 2.9 – Notification UI Live Glass
Theo cấu hình ảnh minh họa người dùng chọn:
- Trong suốt 4/10 (40%); lớp trắng opacity 60% (0.60f).
- Blur 4/10, bán kính tương ứng 7dp theo thang mô phỏng 1.75dp/mức.
- Android 12 trở lên, khi canvas tăng tốc phần cứng: ghi display list của AtmosphericBackdrop và phần BODY bên trong Scaffold vào 2 GraphicsLayer, không ghi chính snackbar/undo. Replay hai layer vào buffer vừa đủ thẻ + lề blur, dùng RenderEffect blur cục bộ, phủ tint trắng 60%, vẽ chữ và nút thông báo sắc nét ở trên.
- Chỉ ghi/cập nhật khi snackbar hoặc undo bar được compose; sau khi thẻ biến mất, giải phóng nội dung display list cũ. Không đọc bitmap toàn màn hình, không xin quyền chụp màn hình, không lưu ảnh.
- Android 11 trở xuống: giữ fallback wallpaper blur 4/10 và alpha tổng 60%; chữ phía sau không bị làm mờ thực sự. Khi không có canvas phần cứng hoặc layer chưa sẵn sàng, Android 12+ dùng lớp trắng bán trong suốt.
- Không đổi hiệu ứng kính của nút/panel khác, cài đặt app, trình cài APK, engine xử lý tệp hoặc GitHub Actions.
- Test thông số alpha, mức blur, quy đổi bán kính và biên giá trị. Kiểm tra tĩnh và ZIP đã thực hiện. Cần build và kiểm thử GPU trên Android (ColorOS 16, MIUI/Android 11 fallback), cả trong lúc cuộn danh sách, chuyển tab và khi thẻ Hoàn tác xuất hiện. Texture/video SurfaceView ngoài Compose không bảo đảm được ghi lại. Điều chỉnh 7dp là tham chiếu từ mô phỏng, hình ảnh thực có thể khác tùy mật độ và GPU.
- Áp dụng: sao lưu mã nguồn; giải nén patch vào thư mục gốc của NextGen 2.9 và ghi đè các tệp cùng tên. Nếu FileManagerApp.kt hoặc NoticeCard đã có sửa đổi riêng, đối chiếu trước khi ghi đè.
