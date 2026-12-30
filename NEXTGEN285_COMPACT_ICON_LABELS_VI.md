# Pro Files NextGen 2.8.5 — Compact icon labels

Nền mã nguồn: NextGen 2.8.4. Tinh chỉnh nút có icon, không xóa icon, không thay đổi nghiệp vụ.

- Thuộc tính tệp: icon vân tay + **Tính MD5/SHA-256**; giữ đầy đủ tên hai thuật toán, cỡ chữ và khả năng tự xuống dòng nếu không đủ chỗ. MD5/SHA-256 thực tế không đổi.
- Xem trên PC: icon bánh răng + Cổng, thư mục & tài khoản; đệm ngang 8dp, icon-text 4dp, căn giữa. Nội dung cài đặt vẫn đầy đủ.
- Dọn rác: Dọn ngay (vẫn hiển thị dung lượng và số mục), Chọn mục cần dọn, Quét lại; trạng thái Đang dọn...; giữ icon và chỉ báo tiến độ.
- Hình nền: Chọn ảnh nền, Sửa góc, Xóa, Đặt lại, Áp dụng. Giữ icon, giảm khoảng cách và đệm; nhóm cùng hàng khi đủ chỗ.
- Drive: Drive/Tải xuống, trạng thái tải có phần trăm; giữ icon và tiến độ, giảm đệm.
- Giải nén: Giải nén (số mục), Giải nén riêng; giữ icon và đích giải nén.
- Xử lý tệp trùng/Hủy thao tác: giữ nhãn đã rõ, chỉ tối ưu khoảng cách và đệm.

Quy tắc: ưu tiên một dòng bằng nhãn ngắn, vừa đủ nghĩa; không ép loại bỏ icon, không ép thu nhỏ font, không cắt nhãn chức năng. Giữ chiều cao tối thiểu của nút đã có và khả năng tăng chiều cao ở màn hẹp; giữ layout, cỡ chữ, màu, callbacks, quyền và hành vi cũ. Không đổi FTP/Web, APK manager, mã máy chủ, cơ sở dữ liệu, Gradle hay applicationId.

Đã cập nhật các kỳ vọng test UI: checksum ở 216dp/font mặc định kiểm tra một dòng và vị trí icon; trường hợp font 130% kiểm tra không tràn và đầy đủ giá trị băm; kiểm tra nhãn cài đặt PC. Chưa chạy Android vì Gradle wrapper không tải được Gradle 9.3.1 (Network is unreachable).

Patch: giải nén đè source 2.8.4. Full Source: toàn bộ dự án. Chỉ sử dụng một trong hai.
