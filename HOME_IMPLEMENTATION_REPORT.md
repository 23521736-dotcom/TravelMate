# Cải thiện trang chủ TravelMate

Phạm vi: đưa trang chủ thành nơi tiếp tục chuyến đi, sử dụng các repository và chức năng đã có. Không bổ sung dịch vụ trả phí, không triển khai đặt phòng thật hoặc thay đổi dữ liệu người dùng để tạo demo.

## 1. Thứ tự nội dung và điều hướng

- Lời chào theo giờ của thiết bị, ảnh đại diện có chữ thay thế khi thiếu ảnh hoặc tải lỗi.
- Tìm điểm đến mở Khám phá; chuông mở Thông báo, hiển thị số chưa đọc, tối đa `99+`; lỗi tải hiển thị `!`.
- Bốn ô Lịch trình, Bản đồ, Chỗ ở, Chi tiêu luôn hiện ngay dưới ô tìm kiếm theo bố cục hai hàng, kể cả khi chưa có chuyến. Khi cần, nút mở hộp chọn chuyến hoặc hướng dẫn tạo chuyến; không tự mở chức năng với tripId rỗng.
- Chuyến đang diễn ra được ưu tiên, sau đó đến chuyến sắp khởi hành gần nhất; nếu chỉ có chuyến đã kết thúc thì chọn chuyến kết thúc gần nhất. Hộp Đổi chuyến cho chọn cả chuyến đã qua. Lựa chọn được giữ trong SavedStateHandle và kiểm tra lại khi danh sách thay đổi.
- Ngày kết thúc được tính trọn ngày theo múi giờ thiết bị. Chuyến có ngày không hợp lệ không được tự coi là đang diễn ra.
- Mở lịch trình đi đúng ngày hiện tại; chuyến chưa khởi hành hoặc đã kết thúc mở ngày đầu. Chuyến đã kết thúc có nhãn ĐÃ KẾT THÚC và lịch trình đã lưu, không hiển thị như sắp khởi hành. Bản đồ mở trong lịch trình cùng chuyến; Chỗ ở mở tab Lưu trú; Chi tiêu mở tab Chi tiêu.
- Khi chưa có chuyến: tạo chuyến hoặc tham gia bằng mã; bốn ô chức năng vẫn hiển thị để người dùng biết tính năng có sẵn. Chuyến chưa có ngày hợp lệ có thể được chọn thủ công để xem/cập nhật, nhưng không tự coi là đang diễn ra. Lỗi tải không được hiển thị như tài khoản mới.
- Thanh điều hướng dưới dùng tiếng Việt.

## 2. Lịch trình, chuẩn bị và chi tiêu

- Hiển thị tối đa ba hoạt động của ngày hiện tại/ngày đầu và hoạt động tiếp theo chưa hoàn thành theo giờ. Không tự đánh dấu hoạt động đã xong khi quá giờ.
- Nếu dữ liệu lịch trình thiếu ngày hôm nay, hiển thị chưa có hoạt động; không lấy hoạt động của ngày trước để gắn nhãn hôm nay.
- Nhắc bổ sung lịch trình, vị trí hoạt động và lựa chọn chỗ ở. Vị trí không hợp lệ cũng được tính là thiếu.
- Chỗ ở có khối riêng, lấy từ Firestore của chuyến được chọn, hiển thị tối đa hai tên khách sạn/địa chỉ và nút mở danh sách đầy đủ. Phân biệt đang tải, lỗi và danh sách rỗng. Đã lưu/đánh dấu đã đặt không phải xác nhận đặt phòng với khách sạn. Backend hiện lưu shortlist.
- Tổng chi chỉ thuộc chuyến được chọn, giữ riêng VND, USD và các loại tiền khác; không dùng tỷ giá cố định. Chỉ tính còn lại/vượt ngân sách nếu toàn bộ khoản chi cùng đơn vị ngân sách.
- Thêm khoản chi chỉ xuất hiện sau khi xác nhận người dùng là thành viên JOINED và có quyền OWNER/EDITOR. Mở biểu mẫu kèm tripId. Quyền ghi vẫn được kiểm tra tại phần chức năng và backend.
- Khi đổi chuyến, dữ liệu chi tiêu, chỗ ở, trạng thái tải và quyền sửa được xóa trong cùng một lần cập nhật; kết quả cũ không được gán vào chuyến mới.

## 3. Khám phá và chi phí API

- Gợi ý sở thích chỉ gồm điểm đến có danh mục phù hợp với sở thích đã chọn. Mục Khám phá loại các điểm đã nằm trong gợi ý sở thích.
- Dữ liệu gợi ý lấy tối đa 24 điểm từ kho điểm đến hiện có; không phải truy vấn toàn bộ điểm du lịch tại Việt Nam.
- Không có đánh giá thì hiển thị chưa có đánh giá; thiếu ảnh dùng biểu tượng thay vì ảnh Hà Nội chung cho mọi nơi.
- Địa điểm lưu trên thiết bị dùng dữ liệu đã tải; có giải thích bản đồ/dữ liệu mới vẫn cần mạng.
- Mở trang chủ không gọi Goong Autocomplete/Detail/Direction/Matrix/Static Map/Trip, không gọi tìm khách sạn hoặc giá Nuitee. Chỉ chức năng được người dùng mở mới sử dụng API tương ứng.
- Ảnh đã có URL vẫn được tải bằng Coil và dùng cơ chế cache hiện hữu. Firebase/Firestore vẫn phát sinh lượt đọc theo gói hiện tại.

## 4. Vòng đời, tài khoản và thông báo

- ViewModel bắt đầu quan sát khi màn hình Home hiện, dừng khi bị ẩn hoặc app ra nền. Nhấn làm mới không tạo thêm các listener trùng.
- Profile thay đổi trong cùng tài khoản không khởi động lại toàn bộ listener chuyến đi. Đổi tài khoản xóa dữ liệu riêng của tài khoản trước.
- Điều hướng phiên đăng nhập phụ thuộc UID và điều kiện hoàn thiện hồ sơ, không phụ thuộc mọi thay đổi thuộc tính người dùng; tránh bị đưa về trang chủ chỉ vì cập nhật thông tin phụ.
- Listener huy hiệu chỉ lấy tối đa 100 thông báo chưa đọc, không đọc toàn bộ lịch sử thông báo trên Home.
- Nhắc chuyến đi chuyển sang WorkManager: kiểm tra khi có mạng, định kỳ 6 giờ; tạo nhắc trước 1–3 ngày. ID cố định theo tài khoản/chuyến/ngày và transaction tạo nếu chưa có giúp tránh ghi trùng hoặc làm thông báo đã đọc thành chưa đọc.
- Đây là nhắc trong ứng dụng, chạy theo lịch tốt nhất của Android. Không phải push đúng giờ, không đảm bảo chạy ngay sau khi tạo chuyến, khi app bị force-stop hoặc khi Android hạn chế nền. Không cần Firebase Cloud Functions hoặc Blaze.

## 5. Cấu trúc mã

- `domain/model/HomeSummary.kt`: quy tắc chọn chuyến, ngày, thời gian hoạt động, gợi ý và cộng tiền theo đơn vị.
- `ui/viewmodel/HomeViewModel.kt`: trạng thái giao diện, điều phối repository theo tài khoản và chuyến được chọn; không gọi SDK mạng trong UI.
- `ui/screen/HomeScreen.kt`: nội dung Compose dùng LazyColumn; callback điều hướng tách khỏi giao diện để kiểm tra độc lập.
- `MainContainer.kt`, `Screen.kt`, `NavGraph.kt`, `TripDetailScreen.kt`: truyền tripId/tab/day/map và giữ trạng thái tab khi quay lại; luồng lưu chỗ ở quay về đúng back-stack entry của Trip Detail.
- `NotificationRepository`/implementation: truy vấn chưa đọc giới hạn và tạo nhắc nếu chưa tồn tại.
- `worker/TripReminderWorker.kt`, `TravelMateApp.kt`: lên lịch nhắc nền, độc lập việc mở Home.

## 6. Kiểm tra thủ công trên ứng dụng

1. Đăng nhập tài khoản chưa có chuyến: Home có lời mời tạo/tham gia; tìm kiếm mở Khám phá, avatar mở Hồ sơ, chuông mở Thông báo. Không có tổng chi giả hoặc thẻ đang đi giả.
2. Tạo hai chuyến, một chuyến bao gồm hôm nay và một chuyến trong tương lai. Home ưu tiên chuyến hôm nay. Đổi chuyến qua menu và mở Chỗ ở/Chi tiêu để kiểm tra đúng tên chuyến.
3. Thêm hoạt động có giờ sớm hơn và muộn hơn hiện tại, đánh dấu một hoạt động đã hoàn thành. Quay Home: hoạt động tiếp theo phải bỏ qua việc đã hoàn thành và giờ đã qua.
4. Mở Lịch trình từ Home: kiểm tra đúng ngày; mở Bản đồ: kiểm tra đúng chuyến/ngày, đóng bản đồ và chuyển tab, quay Home rồi mở lại. Bản đồ chỉ tải khi mở chức năng đó.
5. Hoạt động thiếu vị trí: kiểm tra nhắc bổ sung; thêm địa điểm rồi quay Home và xác nhận số thiếu giảm.
6. Mở Chỗ ở, tìm khách sạn và lưu shortlist. Lưu xong phải quay Trip Detail, không crash; quay Home thấy số chỗ ở đã lưu tăng sau khi tải lại. Không hiển thị đã đặt thật.
7. Thêm khoản chi VND: Home hiển thị tổng và số tiền còn lại. Thêm USD: hiển thị hai tổng, không cộng thành VND và không hiện số còn lại sai. Tài khoản VIEWER không có nút thêm khoản chi trên Home.
8. Chuyển giữa hai chuyến có chi tiêu khác nhau: không xuất hiện tiền/chỗ ở của chuyến trước. Xóa chuyến đang chọn ở phần chi tiết rồi quay Home: tự chọn chuyến hợp lệ còn lại.
9. Chọn sở thích đã có điểm đến phù hợp: kiểm tra mục gợi ý đúng danh mục và không trùng với mục Khám phá. Điểm chưa có review không hiện đánh giá 0 sao.
10. Tắt mạng: thông tin đã lưu có thể tiếp tục hiển thị; lỗi tải chỗ ở/chi tiêu mới có thông báo và thử lại. Bật mạng, nhấn làm mới. Không diễn giải lỗi thành không có chỗ ở hoặc không có chuyến.
11. Đọc thông báo rồi quay Home: huy hiệu giảm. Mở/đóng Home nhiều lần không tạo thêm nhắc chuyến đi giống nhau. Nhắc mới phụ thuộc kỳ chạy nền 6 giờ, không xuất hiện tức thì khi bấm Home.
12. Đăng xuất rồi đăng nhập tài khoản khác: không thấy chuyến/chi tiêu/quyền của tài khoản cũ. Chuyển nền rồi mở lại: dữ liệu được quan sát lại, không cần khởi động lại app.
13. Tài khoản chỉ có chuyến đã kết thúc: bốn ô chức năng vẫn hiện; Home chọn chuyến cũ gần nhất, có nhãn ĐÃ KẾT THÚC. Cuộn xuống thấy lịch trình đã lưu, khối chỗ ở riêng và chi tiêu của chuyến đó.
14. Tài khoản chưa có chuyến: ngay đầu Home vẫn thấy đủ Lịch trình, Bản đồ, Chỗ ở, Chi tiêu. Bấm Chỗ ở phải hiện hướng dẫn tạo/chọn chuyến; không báo danh sách khách sạn rỗng hoặc gọi API với chuyến không tồn tại.

## 7. Kết quả kiểm tra tự động

- Bản Home được khôi phục về giao diện trước đợt làm đẹp: bốn ô chức năng hai hàng, thẻ và màu sắc cũ; giữ các sửa lỗi hiển thị chức năng và xem chuyến đã qua.
- 76 bài kiểm tra JVM: 75 đạt, 1 bài gọi API khách sạn thật được bỏ qua.
- Chạy lại trên APK cuối: 17/17 bài kiểm tra thiết bị đạt trên máy giả lập, gồm Home, điều hướng, Trip Detail, xử lý lỗi tài khoản và migration.
- Build debug, APK kiểm thử và release (có R8) thành công trong lượt khôi phục hiện tại.
- Kết quả kiểm thử giao diện, điều hướng, migration và thiết bị thật của lượt hiện tại được ghi trong `RECOVERY_IMPLEMENTATION_REPORT.md`; không dùng kết quả của mốc sao lưu để thay thế kiểm tra bản mới.
- APK khôi phục: `app/build/outputs/apk/debug/app-debug.apk`.
- Trên điện thoại thật sau đăng nhập lại: bản APK cuối hiện đủ bốn chức năng Home, ba lần mở lạnh không có crash mới, tiến trình mới không ghi nhận PERMISSION_DENIED.

Các kiểm tra giao diện dùng dữ liệu kiểm thử trong APK trên máy giả lập, không thay thế kiểm tra tài khoản thật với Firestore.
