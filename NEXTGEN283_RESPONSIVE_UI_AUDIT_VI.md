# Pro Files NextGen 2.8.3 — Responsive UI audit

Nền: NextGen 2.8.2 PC Layout Fix. Rà soát tĩnh 45 tệp Kotlin trong package UI: giới hạn chiều cao, maxLines, ellipsis, nhóm nút/nhãn và vùng cuộn. Đây là các rủi ro xác định từ mã nguồn, không phải 45 màn hình đã chạy kiểm thử.

| Khu vực | Vấn đề / cách xử lý |
|---|---|
| Thuộc tính tệp | Nút MD5/SHA-256 bị cắt chữ do height(48.dp). Dùng chiều cao tối thiểu, nhãn gọn "Tính mã MD5/SHA-256", bỏ icon lặp, giảm đệm ngang và căn giữa. Một dòng nếu đủ chỗ; xuống dòng khi thực sự cần thiết. |
| Mã kiểm tra | MD5/SHA-256 không còn giới hạn 2 dòng; giá trị hiển thị đầy đủ, sao chép giữ nguyên. Nhãn ô đối chiếu ngắn, hướng dẫn chuyển xuống dòng hỗ trợ. |
| Xung đột dán tệp | Giữ cả hai/Bỏ qua/Ghi đè tự giãn; hai nút ngắn giữ chung hàng nếu đủ rộng, tên tệp trùng hiển thị đầy đủ; dialog cuộn. |
| Tiến độ thao tác | Nút Hủy tự giãn; dialog cuộn. |
| Dọn rác / bản sao | Nhãn chọn, thông tin dung lượng và nút dọn không bị ép một dòng; thanh dưới chuyển hàng khi thiếu chỗ. |
| Hình nền | Các nút chọn/sửa/xóa/đặt lại/áp dụng tự giãn, giảm đệm; nhóm nút có thể cùng hàng, tiêu đề và hướng dẫn tự xuống dòng. |
| Trang chủ / cấp quyền | Nhãn danh mục, số lượng và nút cấp quyền/kho riêng tự giãn; nhóm ngắn giữ một hàng nếu đủ chỗ. |
| Cloud Drive | Trạng thái tải và nhóm mở Drive/tải xuống được phép xuống dòng và chuyển hàng, không thay đổi nghiệp vụ. |
| Điều hướng / lựa chọn | Nhãn dưới biểu tượng tự xuống dòng khi cần thay vì chấm lửng. |
| Bộ lọc tài liệu / tệp nén | Nhãn và số lượng tự giãn, lưới 2/3 cột tùy chiều rộng và font. |
| Phân tích dung lượng | Tiêu đề khu vực và chú giải không còn ép 1 dòng. |
| Thuộc tính nhiều tệp / album | Nội dung có thể cuộn, nhãn và giá trị co giãn; rút ngắn nhãn nhập album và đưa hướng dẫn xuống dòng riêng. |

Quy tắc: chiều cao tối thiểu 48dp cho nhóm nút đã sửa; nhãn ngắn ưu tiên một dòng, không thu nhỏ font tùy tiện; ResponsiveActionGroup dùng ngưỡng chiều rộng theo từng nhóm và fontScale, chuyển sang một cột nếu không đủ chỗ. Không xóa dấu ba chấm của tên tệp/list preview, tab hoặc dữ liệu bảng tính vốn có giới hạn hiển thị có chủ đích.

## Kiểm thử
- Bổ sung ResponsiveUiRegressionTest (4 trường hợp): nhãn checksum một dòng ở font 100%, text layout và giá trị băm thực của "abc" tại 216dp/font 130%, nhóm nút dài chuyển hàng ở 280dp/font 130%, nhóm nút ngắn vẫn chung hàng ở 240dp/font 100%.
- Các test dùng kết quả đo layout Compose, chưa chạy được trên Android vì Gradle 9.3.1 không tải được (Network is unreachable). Không có xác nhận giao diện thiết bị thực tế.
- Kiểm tra tĩnh 17 chỗ height(48.dp) của nút đã đổi thành heightIn(min = 48.dp), chỉ giữ hai height(48.dp) cho lưới Excel. Giữ các chiều cao thanh tiến trình, vùng ảnh, biểu đồ và layout bảng tính có chủ đích. Các vị trí ellipsis còn lại cần kiểm thử thực tế, đặc biệt navigation rail, đường dẫn/tiêu đề dài, chế độ ngang và font >130%.
- Chạy: ./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.ResponsiveUiRegressionTest
- Kiểm tra thiết bị OPPO/ColorOS và MIUI, font mặc định/tăng cỡ, chế độ tối/sáng, màn hình 280–400dp. Kiểm tra thêm bản 2.8.2 ViewOnPcUiRegressionTest.

## Áp dụng
Giải nén patch đè vào thư mục gốc source 2.8.2 hoặc dùng full source 2.8.3. Chỉ chọn một. Giữ cấu hình ký và thông tin dự án. Không thay đổi logic nghiệp vụ, quyền, applicationId, cấu hình Gradle, database hay mã máy chủ.
