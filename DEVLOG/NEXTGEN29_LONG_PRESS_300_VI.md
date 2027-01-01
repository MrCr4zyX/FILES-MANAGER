# Pro Files NextGen 2.9 — Long Press 300 ms
Ngày 01/01/2027. Baseline: File Operations Engine 5.0 Preview.
## Thay đổi
- Ngưỡng nhấn giữ 300 ms cho file/folder ở 5 renderer (6 nhóm style bao gồm Compact/Detail dùng chung một renderer).
- Cục bộ từng item thông qua LocalViewConfiguration, giữ combinedClickable chuẩn Compose; không tự xử lý pointer hoặc đổi thiết lập hệ thống. Nếu máy đã có ngưỡng dưới 300 ms, giữ ngưỡng đó. Nếu máy đặt ngưỡng >500 ms (có thể phục vụ trợ năng), giữ nguyên.
- Mỗi item quan sát cặp isSelected/isSelectionMode bằng derivedStateOf policy so sánh cấu trúc, không nhận toàn bộ set path dưới dạng giá trị. BackHandler chỉ quan sát mode; các thanh công cụ và điều kiện hộp thoại đọc state tại nơi sử dụng. Khi mới vào chế độ chọn, checkbox/border vẫn cần cập nhật các item hiển thị; không cam kết không còn khựng.
- Không đổi ViewModel nghiệp vụ, thao tác file, menu, blur hoặc bố cục. Atomic Move thử nghiệm giữ mặc định tắt.
## Kiểm thử
- PASS kiểm tra tĩnh và so sánh byte với 5.0: 4 file Kotlin chính và 2 file test mới; các file khác không đổi.
- Bổ sung unit test timing, Android instrumentation test 350ms hold không đồng thời gọi click trên từng style, tap nhanh và swipe không chọn file. Chưa chạy các test này.
- Gradle wrapper 9.3.1 không tải được (Network is unreachable), chưa biên dịch hoặc đo thực tế. Không xác nhận đã đạt 300ms trên MIUI. Mức giảm 40% chỉ là ngưỡng 500→300, không phải phép đo tổng độ trễ.
## Cài đặt
Sao lưu mã nguồn. Giải nén, chép đè app/ và DEVLOG/ vào gốc dự án (có settings.gradle.kts). Patch nối tiếp 5.0, không cần Python/PowerShell. Nếu chưa cài 5.0, cài ZIP 5.0 trước rồi ZIP này. Nếu đã chỉnh các file UI sau 5.0, đối chiếu trước khi ghi đè.
## Kiểm thử thực tế
Chạm mở file, giữ khoảng 0.3–0.4 giây chọn file, chọn thêm/bỏ chọn, chọn theo đoạn/chọn tất cả, cuộn nhanh, giữ khi cuộn dừng, đổi danh sách/lưới, đóng selection. Kiểm tra tab thường, thùng rác, hai khung và thư mục nhiều ảnh; tránh thử trên dữ liệu duy nhất.
