# Kiểm tra app bằng thao tác trên giả lập — 20/12/2026

## Phạm vi và cách thực hiện

Kiểm tra bản Home hoàn thiện chức năng và các luồng nối với Trip Detail: lịch trình, địa điểm Goong, bản đồ, chỗ ở, chi tiêu, thông báo, ảnh và điều hướng. Thao tác thực trên app qua chạm, nhập liệu, chọn ngày, Back, xoay màn hình, chuyển nền và mở lại. Kiểm thử tự động dùng để kiểm tra hồi quy sau khi sửa.

Mốc nguồn ban đầu: `2e481c2` (update recovery). Bản Git và toàn bộ `app/src`, gồm các build variant, đã sao lưu ở `../TravelMate-audit-backups/20261220/`. Không chỉnh sửa chuyến có sẵn. Dữ liệu mới dùng tên `QA_20261220_1650_HANOI`; ghi lại ID để dọn đúng dữ liệu do lượt kiểm tra tạo.

## Phát hiện trong vòng khảo sát đầu

| Mã | Bằng chứng | Mức độ / xử lý |
|---|---|---|
| ENV-01 | Goong và Firestore có SSLHandshakeException / Trust anchor not found trên giả lập. | Thiết lập CA phát triển trên giả lập và cấu hình tin cậy cho bản debug, giữ kiểm tra TLS và hostname. |
| FORM-01 | Bấm Tiếp tục ở bước Thông tin khi chưa nhập gì vẫn sang bước Ngày đi. XML: `create-empty-next.xml`. | P2: kiểm tra dữ liệu từng bước, hiển thị lỗi ngay tại bước đang nhập. |
| MONEY-01 | Trip Detail có quy đổi USD/EUR bằng tỷ giá cố định và hiển thị VND; Home tách tiền tệ. | P1: tái hiện bằng khoản chi QA, thống nhất tính/hiển thị theo tiền tệ ngân sách và phân biệt tiền khác đơn vị. |
| STATE-01 | Bước tạo chuyến và nhiều bộ lọc đang dùng remember; cần kiểm tra mất trạng thái khi xoay/quay lại. | Kiểm tra thực tế trước khi chốt sửa. |
| NOTIFY-01 | Cảnh báo ngân sách được tạo lại từ luồng đọc chi tiêu, chưa có ID cố định/tripId. | Kiểm tra phát sinh trùng và điều hướng rồi sửa theo kết quả. |

## Kế hoạch thực hiện liên tục

1. **Môi trường và bản chạy**: xác nhận đúng mã nguồn/APK; thiết lập CA trên giả lập, kiểm tra lại một truy vấn Goong và Firestore, chụp màn hình và lưu log. Dùng cơ chế debug-overrides theo [Android Developers](https://developer.android.com/privacy-and-security/security-config#debug-overrides); không tắt xác minh TLS.
2. **Home và tạo chuyến**: kiểm tra đủ bốn mục, chuyến cũ, bộ chọn chuyến; thử bỏ trống tên/địa điểm/ngày, ngân sách không hợp lệ; tạo chuyến QA, xoay màn hình ở bước trung gian và kiểm tra quay lại.
3. **Lịch trình và địa điểm**: thêm/sửa/xóa hoạt động trên chuyến QA; xác nhận tỉnh/thành theo chuyến, khoảng cách từ mốc, chọn/bỏ/hủy địa điểm; kiểm tra giờ, ghi chú và chuyển ngày. Mở bản đồ một ngày/toàn chuyến, chú giải, điểm thiếu tọa độ; chỉ yêu cầu tuyến đường khi bấm nút tương ứng.
4. **Chỗ ở**: tìm thật, đổi loại/bán kính, danh sách/bản đồ, bộ lọc, ảnh/mô tả/đánh giá; lưu shortlist vào chuyến QA, quay lại, mở lại và xóa; kiểm tra lỗi mạng và thử lại. Không triển khai đặt phòng/thanh toán thật.
5. **Chi tiêu và thông báo**: thêm/sửa hoặc xóa khoản chi QA, so sánh Home/Tổng quan/Chi tiêu, thử tiền khác đơn vị và vượt ngân sách; kiểm tra cảnh báo không trùng khi mở lại và thông báo mở đúng chuyến.
6. **Ảnh và vòng đời**: hủy chọn ảnh; thử chọn nhiều ảnh từ ảnh fixture của lượt QA; kiểm tra tiến trình/lỗi tải. Chuyển tab, Back, xoay, chạy nền, mở lạnh; tắt/bật mạng trong giả lập rồi khôi phục kết nối.
7. **Sửa và kiểm tra lại**: sửa theo nhóm lỗi đã có bằng chứng; giữ logic nghiệp vụ tại domain/ViewModel/repository, giữ callback điều hướng ở UI. Thêm kiểm thử cho lỗi có nguy cơ tái diễn. Build debug/release có R8 và chạy bộ kiểm tra liên quan.
8. **Chốt kết quả**: bảng từng ca đạt/lỗi/chưa xác minh, đường dẫn ảnh/log, bước kiểm tra thủ công sau sửa; dọn dữ liệu QA do lượt kiểm tra tạo và lưu bản nguồn/APK đã kiểm tra.

## Kết quả chi tiết

Các kết quả dưới đây thuộc lượt chạy ngày 20/12. Kiểm thử tự động dùng dữ liệu giả được ghi riêng, không thay thế thao tác trên app với dịch vụ thật.

### Lỗi đã sửa

| Mã | Tái hiện / nguyên nhân | Thay đổi và kiểm tra lại |
|---|---|---|
| ENV-01 | Firestore và Goong lỗi chuỗi chứng chỉ trong môi trường có Avast HTTPS inspection. | Cài CA công khai lên giả lập kiểm thử; chỉ debug tin CA người dùng qua `debug-overrides`. Goong autocomplete, bản đồ, Directions, Firestore và Supabase đã hoạt động thật. Release giữ cấu hình tin cậy mặc định. |
| FORM-01 | Để trống tên rồi bấm Tiếp tục vẫn sang bước 2. | ViewModel kiểm tra từng bước, ngày nghiêm ngặt, ngân sách hữu hạn và không âm. Đã thao tác lại: tên trống giữ bước 1 và báo lỗi. Nhập dở rồi xoay vẫn giữ nội dung. |
| NAV-01 | Xoay tại Chi tiêu hoặc Tìm chỗ ở làm quay về Home. | Điều hướng phiên đăng nhập chỉ chuyển màn hình khi cần; giữ back stack đã khôi phục. Đã xoay ngang/dọc tại Chi tiêu: vẫn ở chuyến QA và tab cũ. |
| MONEY-01 | Ngân sách 100 USD, chi 10 USD lại hiện VND, hết ngân sách. | Chính sách tính ngân sách chung tại domain; giữ nguyên đơn vị tiền. Home và Trip Detail dùng cùng quy tắc. Đã xác nhận 10 USD / 100 USD → còn 90 USD; thêm 70 USD → còn 20 USD. Biểu đồ tách loại tiền. |
| MONEY-02 | Thêm chi tiêu cho chuyến USD mặc định chọn VND; nút nhập nhanh luôn là 50K–2M. | Mặc định theo tiền tệ chuyến, giữ lựa chọn khi xoay, ký hiệu phù hợp; nút nhập nhanh theo đơn vị được chọn. Đã thấy USD mặc định khi mở form trên chuyến QA. |
| NOTIFY-01 | Một khoản chi tạo liên tục cảnh báo sai; 12 thông báo QA được ghi trong các lần mở bản cũ. | ID cảnh báo ổn định theo chuyến/ngân sách/ngưỡng, ghi nếu chưa tồn tại, có tripId. Đã dọn đúng thông báo QA cũ. Ngưỡng 80% tạo một cảnh báo, ngưỡng 100% tạo thêm một cảnh báo; mở lại không trùng. Sau đọc, cảnh báo 80% vẫn giữ đã đọc trên Firestore. |
| NOTIFY-02 | Bấm thông báo mở chi tiết chỉ có vòng tải vô hạn; không đánh dấu đã đọc. | Chờ kết quả sau Loading; có trạng thái thiếu dữ liệu/lỗi/thử lại. Đã mở thông báo thật, đọc nội dung và bấm Quản lý chi tiêu: vào đúng chuyến QA/tab Chi tiêu. Ca hồi quy cũng đạt. |
| TIME-01 | `25:99 SA` được lưu thành hoạt động thật. | UI và repository dùng chung bộ phân tích giờ hợp lệ; giữ hỗ trợ HH:mm và SA/CH/AM/PM. Đã thao tác lại: giờ sai hiện lỗi và không lưu. |
| PLACE-01 | Hủy hộp chọn có thể áp dụng vị trí mới; tác vụ bị hủy còn cờ busy gây khóa lưu. | Tách Hủy / Xong; chỉ Xong cập nhật bản nháp, đóng tìm kiếm xóa busy. Đã bỏ vị trí rồi Hủy: Hồ Hoàn Kiếm cũ vẫn được gắn. |
| STATE-01 | Bộ lọc chỗ ở, khách/phòng/ghi chú và bản nháp hoạt động dùng trạng thái chỉ sống trong composition. | Dùng trạng thái có thể lưu/khôi phục; không ghi đè form chỗ ở đã nhập khi dữ liệu tiêu chí tải lại. Đã chọn Hotel → xem chi tiết → Back: chip Hotel vẫn được chọn. |
| IMAGE-01 | Ảnh bìa/hoạt động đọc toàn bộ byte trên luồng UI, lỗi đọc có thể văng ra callback. | Dùng bộ giảm kích thước ảnh sẵn có trên IO; báo lỗi đọc ảnh, khóa nút khi đang xử lý. Tải nhiều ảnh của gallery đã được thử riêng: 2/2 thành công. |
| DATA-01 | Xóa tài liệu chuyến không xóa subcollection chỗ ở. | Thêm các chỗ ở của đúng chuyến vào thao tác xóa. Đã xóa chuyến QA qua app: tài liệu chuyến trả 404; stays, members, logs và expenses đều không còn tài liệu liên quan. |
| CONTENT-01 | Tổng quan hiện dự báo thời tiết cố định giả. | Thay bằng thông tin chưa có dữ liệu thời tiết; không bổ sung API hay số dự báo không có nguồn. |

### Các thao tác đã chạy với dữ liệu thật

| Luồng | Thao tác | Kết quả quan sát |
|---|---|---|
| Home | Mở app, chọn chuyến QA, mở tính năng, chạy nền rồi quay lại. Chọn thêm chuyến đã kết thúc. | Hiện đủ Lịch trình / Bản đồ / Chỗ ở / Chi tiêu; điều hướng có ngữ cảnh chuyến. Chuyến đã kết thúc mở được cả lịch trình, lưu trú và chi tiêu. |
| Tạo chuyến | Chọn Chùa Một Cột bằng gợi ý Goong; ngày 20–22/12/2026; ngân sách 100 USD. | Firestore thật lưu chuyến và tỉnh Hà Nội, tọa độ hợp lệ. |
| Lịch trình | Thêm QA_WALK tại Hồ Hoàn Kiếm; QA_TEMPLE tại Văn Miếu; sửa giờ hoạt động. | Hai hoạt động có tọa độ, tỉnh, tên địa điểm lưu trên Firestore. |
| Gợi ý trong khu vực | Tìm địa điểm theo ngữ cảnh Hà Nội. | Hiện khoảng cách tham khảo; hoạt động sau lấy QA_WALK làm mốc. |
| Bản đồ | Mở bản đồ lịch trình, xem chú giải, tính đường ngày 1. | Nền bản đồ hiện được; hai nhãn 1.1/1.2; tuyến ô tô 3,5 km, 17 phút; không cộng thời gian dừng. |
| Tìm chỗ ở | Mở từ chuyến, lọc Hotel / Hostel, mở chi tiết rồi quay lại. | Dịch vụ thật trả 20 khách sạn; Hostel không có kết quả trong tập đã tải và có nút xóa lọc. |
| Chi tiết khách sạn | Mở Peridot Grand Luxury Boutique Hotel và cuộn tới đánh giá. | Có ảnh, điểm 9,8/10, số đánh giá, mô tả đã xử lý HTML, nội dung đánh giá tích cực/tiêu cực và điểm từng khách; không giả địa chỉ khi nguồn chưa cung cấp. |
| Shortlist | Lưu khách sạn với ghi chú QA_STAY. | Chuyến hiển thị chỗ ở cân nhắc; Firestore có một stay; không tạo đặt phòng/thanh toán. |
| Chi tiêu | Thêm 10 USD, 70 USD, 20 USD, sau đó 1.000 VND. | Các mốc còn 90/20/0 USD đúng. Khi trộn tiền, hiện riêng 100 USD và 1.000 VND, giải thích chưa quy đổi và không đưa số còn lại sai; có chip USD/VND cho biểu đồ. |
| Nhiều ảnh | Chọn cùng lúc hai ảnh màu tạo riêng cho QA bằng Android Photo Picker. | Hiện “Đã tải lên 2 ảnh”; Firestore có hai URL. |
| Mất mạng | Tắt Wi-Fi và dữ liệu trên giả lập, bấm tìm lại chỗ ở; bật mạng và tìm lại. | Hiện lỗi kết nối và Thử lại; sau khôi phục tải lại được 20 khách sạn và mở được chế độ bản đồ. |
| Vòng đời | Xoay Chi tiêu, xoay bản nháp tạo chuyến, bấm Home Android rồi mở lại. | Giữ màn hình/tab và nội dung nhập dở trên bản sửa; không có crash được quan sát trong các bước này. |

### Hướng dẫn kiểm tra thủ công lại

1. **Mở app/Home**: dùng tài khoản hiện có, mở cả bốn nút tính năng. Đổi sang một chuyến đã qua và kiểm tra vẫn xem được lịch trình, chỗ ở, chi tiêu. Không đổi ngày chuyến thật.
2. **Tạo chuyến QA mới**: để trống tên → Tiếp tục phải báo lỗi tại bước 1. Nhập tên, gõ Hà Nội/Chùa Một Cột và chọn gợi ý; chọn ngày hợp lệ; nhập ngân sách 100 USD. Xoay ở bước giữa: phải giữ bước và dữ liệu. Chỉ tạo chuyến có tên QA riêng.
3. **Hoạt động/địa điểm**: thêm hoạt động 09:00 tại Hồ Hoàn Kiếm, hoạt động sau tại Văn Miếu. Gợi ý phải thuộc ngữ cảnh Hà Nội và có khoảng cách. Đổi lựa chọn rồi Hủy: giữ vị trí cũ; Xong mới áp dụng. `25:99 SA` phải bị từ chối; 14:30 hoặc 02:30 CH phải hợp lệ.
4. **Bản đồ**: mở toàn chuyến/ngày; đối chiếu số N.M với danh sách và chú giải. Chờ nền tải xong. Bấm tính đường mới phát sinh yêu cầu tính tuyến; không nhầm khoảng cách đường chim bay với quãng đường lái xe.
5. **Chỗ ở**: tìm, đổi bộ lọc, mở chi tiết, Back; bộ lọc phải được giữ. Kiểm tra ảnh, mô tả, giá/đánh giá hoặc thông báo thiếu dữ liệu. Lưu shortlist với ghi chú riêng; mở lại tab Lưu trú để xác nhận. Không bấm luồng đặt/thanh toán ngoài phạm vi.
6. **Tiền/thông báo**: chuyến 100 USD, thêm 10 USD → còn 90; thêm 70 USD → còn 20 và một cảnh báo 80%. Đọc cảnh báo → Quản lý chi tiêu phải mở đúng chuyến/tab. Mở lại/xoay không tạo bản trùng và không chuyển đã đọc về chưa đọc. Nếu thêm VND, phải hiện từng loại tiền và không tự suy ra ngân sách còn lại bằng tỷ giá cố định.
7. **Ảnh/mạng/vòng đời**: hủy picker không báo thành công giả; chọn hai ảnh → có tiến trình/kết quả, hai ảnh xuất hiện. Tắt mạng thử lại tìm chỗ ở → báo lỗi rõ; bật lại → thử lại được. Chạy nền/mở lại/xoay tại các form đang nhập.
8. **Dọn QA**: xóa đúng chuyến mới tạo sau kiểm tra; xác nhận không còn stay/khoản chi/tham chiếu của chuyến đó. Chỉ dọn ảnh và thông báo tạo bởi chuyến QA.

### Bằng chứng và phần chưa xác minh

- XML/screenshot/log: `app/build/manual-audit-20261220/`. Ví dụ: `map-delayed-baseline.png`, `map-route-baseline.png`, `photo-upload-result-baseline.png`, `fixed-invalid-time-result.png`, `fixed-usd-summary.xml`, `fixed-detail-portrait.xml`, `fixed-search-detail-return.xml`.
- JVM: 84 ca, 83 đạt, 1 bỏ qua theo cấu hình (gọi trực tiếp hotel gateway); 0 thất bại, 0 lỗi. Báo cáo HTML: `app/build/startup-isolated/reports/tests/testDebugUnitTest/index.html`.
- Android instrumentation: 20/20 đạt trên giả lập. Gồm 17 ca hiện có và 3 ca mới cho validation wizard, hủy lookup địa điểm và thông báo Loading→Success/missing. Các ca này dùng fixture, không tạo dữ liệu khách sạn/chuyến thật. Log: `instrumentation-results.log`.
- Build debug + AndroidTest + JVM + release/R8 thành công trong `verification-build.log`. Lượt build chốt sau khi dọn khoảng trắng ghi tại `final-build.log`.
- Đã dọn chuyến QA, 4 khoản chi, 1 stay, các thành viên/lịch sử của chuyến, 2 ảnh trên Supabase và các thông báo QA. Không xóa chuyến hay ảnh có sẵn. Bằng chứng: `qa-cleanup-server.json`, `qa-storage-cleanup.json`.
- Manifest release không tham chiếu cấu hình CA debug và không bật debuggable. Lượt chạy mạng thật thực hiện với debug APK; không tuyên bố đã chạy mạng release trong môi trường Avast dùng CA phát triển.
- Thu gom ảnh không còn được tham chiếu trên Storage cho toàn hệ thống chưa được bổ sung. Hai ảnh của lượt QA đã được xóa riêng bằng đúng đường dẫn thuộc chuyến QA; kết quả xóa trả hai đối tượng. Không coi việc xóa tài liệu Firestore là tự động xóa file Storage.
- Không có thẻ CCCD thật/camera thật trong lượt giả lập; không xác nhận quét CCCD ngoài thiết bị thật. Quyền giữa hai tài khoản và việc thanh toán/đặt phòng thực tế không thuộc lượt thử này.
- Ảnh/đánh giá/giá hoặc địa chỉ khách sạn phụ thuộc nội dung dịch vụ trả về. Không có dữ liệu không đồng nghĩa ứng dụng đã xác nhận hết phòng.
- Không tuyên bố đã hết mọi lỗi: các kết quả đạt chỉ áp dụng cho cấu hình giả lập và các ca nêu trong báo cáo.

### Bàn giao

- Giả lập: Pixel 9, Android 17, thiết bị ADB `emulator-5582`. Bản cuối đã cài bằng cập nhật giữ dữ liệu, mở lại Home, đủ bốn nút tính năng. Log AndroidRuntime của lượt chạy cuối không có FATAL EXCEPTION.
- APK debug có thể cài: `app/build/outputs/apk/debug/app-debug.apk`.
- SHA-256 APK debug: `ABA52BABF4D7485AA65D39D571C66A5B2962DE29E13DBF6D9DE30872BD628F64`.
- Release build: `app/build/startup-isolated/outputs/apk/release/app-release-unsigned.apk`; chưa ký phát hành.
- Build chốt: `final-build.log`, thành công cả debug, AndroidTest, JVM và release/R8. `git diff --check` không có lỗi khoảng trắng.
- Bản nguồn, bản vá, báo cáo, APK và bằng chứng chọn lọc được lưu ngoài thư mục build tại `../TravelMate-audit-backups/20261220/final-reviewed/`. Không commit, reset Git hoặc triển khai backend/rules trong lượt này.
