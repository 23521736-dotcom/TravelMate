# Rà soát mức độ hoàn thiện chức năng và kế hoạch bổ sung TravelMate

Ngày rà soát: 20/12/2026. Đây là kế hoạch sản phẩm và triển khai dựa trên mã nguồn đang làm việc, gồm cả các bản sửa của lượt QA trước; không dựa riêng vào commit HEAD.

## 1. Kết luận và cách đánh giá

Ứng dụng có các luồng chính hoạt động, nhưng chưa đồng đều về mức hoàn thiện. Phần thiếu tập trung vào quản lý dữ liệu sau khi tạo: tìm lại, chỉnh sửa, chọn nhiều, xóa có xác nhận, theo dõi lỗi và khôi phục khi một bước thất bại. Gallery là trường hợp rõ nhất: có tải/xem/xóa từng ảnh trong chuyến, nhưng chưa có thư viện ảnh chung.

Không coi “có màn hình”, “có hàm repository” hoặc “có dialog trong source” là đã hoàn thành tính năng. Một luồng hoàn thiện phải có điểm vào rõ ràng, xử lý dữ liệu thật, quyền thao tác, trạng thái tải/rỗng/lỗi, điều hướng quay lại và tiêu chí kiểm tra được.

Nhãn bằng chứng:

- **UI**: đã trực tiếp mở/thao tác trong lượt rà soát này.
- **Source**: xác nhận từ màn hình, ViewModel, repository hoặc model hiện tại; chưa nhất thiết tái hiện bằng dữ liệu mới trên app.
- **QA trước**: đã chạy thật ở lượt kiểm tra ngay trước, ghi trong `APP_MANUAL_AUDIT_20261220.md`; không tính là vừa chạy lại.
- **Cần thử**: rủi ro hoặc kịch bản chưa đủ bằng chứng để kết luận đang lỗi.

Lượt này đọc năm tab chính và các luồng đăng nhập/hồ sơ, chuyến đi, lịch trình, bản đồ, chỗ ở, ảnh, chi tiêu, đánh giá, yêu thích, AI, thông báo và đồng bộ. Trên giả lập đang đăng nhập, đã kiểm tra điểm vào thư viện trong Hồ sơ, mở Cài đặt, bấm Ngôn ngữ và mở Chi tiêu tổng. Không đăng xuất, không nạp dữ liệu mẫu, không xóa dữ liệu có sẵn, không sửa code chức năng hay triển khai backend. Không chạy lại bộ kiểm thử/build vì đây là lượt khảo sát và lập kế hoạch.

## 2. Ma trận chức năng

| Nhóm | Đã có | Phần chưa hoàn thiện / việc cần làm | Bằng chứng, ưu tiên |
|---|---|---|---|
| Đăng nhập, đăng ký, OTP, mật khẩu | Có màn hình, validation và lời gọi repository; phiên thật đã hoạt động trong QA trước. | Kiểm tra riêng OTP sai/hết hạn/gửi lại, khôi phục phiên khi mất mạng và quay lại sau xác thực. Chưa kết luận lỗi các luồng gửi email vì không thực hiện gửi lại trong lượt này. | Source + QA trước; cần thử trước bàn giao. |
| Home | Đủ bốn mục lịch trình/bản đồ/chỗ ở/chi tiêu; mở được chuyến đã qua. | Giữ bố cục hiện tại; thêm điểm vào thư viện tại Hồ sơ trước, tránh thay toàn bộ Home. Cần trạng thái hoạt động nền/lỗi đồng bộ dễ tìm. | UI + QA trước; P2. |
| Danh sách chuyến | Có tìm kiếm, lọc trạng thái, tạo/tham gia/mở chuyến. | Nút mũi tên trên ảnh có callback rỗng. Nút tải lại đang không khởi động lại khi subscription còn active, cần phân biệt đang theo dõi với đã lỗi. Kiểm tra badge vai trò khi thành viên đổi quyền mà danh sách ID chuyến không đổi. | Source; P1/P2. |
| Sửa chuyến | Đổi thông tin/ngày, cảnh báo mất ngày có hoạt động. | Ngân sách được nạp vào form bằng `toInt()`, làm mất phần thập phân. Giá trị `done`/`cancelled` ở form chưa thống nhất với `completed` và trạng thái tính từ ngày. Bản nháp có thể bị ghi đè bởi `LaunchedEffect(trip)`; cần thử đồng thời hai máy. Đổi điểm đến chỉ xóa tọa độ cũ, chưa có trải nghiệm chọn địa điểm như lúc tạo. | Source; P1. |
| Lịch trình | Thêm/sửa/xóa, hoàn thành hoạt động, gắn địa điểm và xem bản đồ. Giờ sai đã được chặn. | Xóa/sửa cần báo lỗi đầy đủ, xác nhận thao tác mất dữ liệu và giữ bản nháp. Cần hợp đồng rõ khi đổi ngày làm ảnh hưởng lưu trú/hoạt động liên kết. | Source + QA trước; P1/P2. |
| Tối ưu lịch trình | Có xác định điểm, gọi tối ưu, xem trước và bảo vệ giờ cố định. | Logic từ chối đổi thứ tự mọi hoạt động có giờ, trong khi form hiện yêu cầu giờ. Cần phân biệt giờ cố định và hoạt động linh hoạt để tối ưu thực sự hữu ích; không bỏ cơ chế bảo vệ hiện có. | Source; P2, cần quyết định nghiệp vụ. |
| Bản đồ Goong | Gợi ý trong tỉnh, khoảng cách từ mốc, bản đồ ngày/toàn chuyến, chú giải, tính tuyến khi yêu cầu. Có cache phiên và giới hạn một số thao tác. | Kiểm tra số lượt gọi khi Back/xoay/mở lại; giữ các kết quả còn hợp lệ. Làm rõ loại khoảng cách, phương tiện và thời điểm tính. Không tải mọi tuyến mọi ngày chỉ vì mở màn hình. | Source + QA trước; P2. |
| Tìm khách sạn | Tìm thật, lọc/sắp xếp tập đã tải, danh sách/bản đồ, ảnh/mô tả/review/giá có trạng thái. | Quay lại từ chi tiết đang gọi lại `searchForTrip`; repository có cache nhưng UI vẫn có thể xóa danh sách/rates và tải lại. Cần giữ trang đã tải, vị trí cuộn và tiêu chí còn hiệu lực; kiểm tra tránh gọi trùng. | Source + QA trước; P2. |
| Chỗ ở đã lưu | Lưu shortlist vào Firestore, xem danh sách và xóa. | Card chưa có luồng mở lại để xem/sửa ghi chú/ngày/khách. Backend cưỡng chế shortlist, giá 0, không liên kết lịch trình/chi tiêu. Các dialog cảnh báo đã có file nhưng chưa được nối vào luồng này. Đọc stays hiện là một lần từ server, không phải listener thời gian thực. | Source; P1/P2. Không coi thanh toán thật là phần phải bổ sung. |
| Ảnh trong chuyến | Chọn nhiều ảnh, nén, tải lên, tiến trình, mở một ảnh, xóa từng ảnh. | Thiếu thư viện chung, album, chọn nhiều/xóa hàng loạt, xác nhận xóa, thông tin ảnh, vuốt/phóng to, xử lý lỗi xóa và dọn file Storage. | Source + QA trước; ưu tiên trọng tâm. |
| Chi tiêu trong chuyến | Thêm/xóa, tổng ngân sách và biểu đồ theo đơn vị tiền, cảnh báo theo ngưỡng. | Chưa có điểm vào sửa khoản chi dù repository có `updateExpense`. Lỗi xóa chưa được phản hồi đầy đủ. Cần xác nhận xóa và giữ lựa chọn/bộ lọc khi quay lại. | Source + QA trước; P1. |
| Chi tiêu tổng/ngân sách tháng | Có thống kê, giao dịch gần đây, thiết lập ngân sách. | Tỷ giá cố định trong ViewModel; danh sách lại nhân mọi ngoại tệ với 25.000, khác tổng. “Xem tất cả” chưa xử lý. Chưa có quản lý lịch sử giao dịch đầy đủ và chọn tháng để xem. | UI + Source; P1. |
| Khám phá | Tìm địa điểm, phân loại dữ liệu local, gợi ý online, tìm bằng giọng nói. | “Tìm kiếm gần đây” là ba chuỗi mẫu và không bấm tìm lại được. Lỗi tải danh sách chưa được trình bày đầy đủ. Bộ lọc category chưa áp dụng vào danh sách online trộn chung; cần phân biệt điều gì API hỗ trợ. | Source; P1/P2. |
| Chi tiết địa điểm/thời tiết | Có nội dung, đánh giá, bản đồ/đường đi, yêu thích, lưu offline. | Còn nhánh sinh đánh giá mẫu cho ID Geoapify khi không có review; còn giá trị rating mặc định. Cần bỏ dữ liệu giả khỏi luồng thật, tách lỗi review khỏi “chưa có đánh giá”. Thời tiết tại Tổng quan chuyến chưa được nối với dữ liệu thời tiết thật đã có ở chi tiết địa điểm. | Source; P1 cho đánh giá giả, P2 cho thời tiết. |
| Viết/đọc đánh giá | Viết kèm ảnh, xem của tôi, xóa có xác nhận; có xử lý một số trường hợp offline. | Submit lấy lần phát đầu của Flow bằng `.first()` nên có thể lấy Loading và báo không tìm thấy địa danh. Chưa sửa đánh giá, bản nháp dễ mất khi xoay; chọn nhiều đợt có thể trùng/vượt tổng giới hạn mong muốn. Xóa review chưa thu gom ảnh Storage. | Source; P1/P2. |
| Yêu thích | Lưu ID trong hồ sơ, danh sách và bỏ yêu thích. | Danh sách lấy giao của ID với dữ liệu Room đã có; máy mới hoặc sau xóa cache có thể thiếu địa điểm đã lưu. Cần resolve theo ID/snapshot được phép và phân biệt tải/lỗi/rỗng. | Source; cần thử khác thiết bị; P2. |
| Thông báo | Danh sách, đã đọc/tất cả đã đọc, chi tiết, điều hướng; có worker nhắc trước chuyến. | Chưa lọc chưa đọc/theo loại, xóa, phân trang. List chưa xử lý lỗi riêng. Cảnh báo ngân sách tháng không có tripId nên cần đích mở Chi tiêu tổng. Worker hiện tạo thông báo trong app, chưa phải thông báo hệ thống đúng giờ. | Source + QA trước; P1/P2. |
| AI | Chat có dữ liệu chuyến/chi tiêu và lỗi API. | Context cộng các loại tiền rồi gắn nhãn VND; chụp dữ liệu lúc khởi tạo nên dễ cũ sau khi thêm chi tiêu. Chưa có thử lại tin thất bại, hủy gửi/lịch sử bền vững. Nút nổi có thể kéo khỏi màn hình. | Source; P1 cho số tiền, P2/P3 cho trải nghiệm. |
| Hồ sơ/avatar/QR CCCD | Sửa hồ sơ, avatar, sở thích, QR và lưu thông tin đã có. | Thư viện ảnh chung chưa có mục truy cập. Kiểm tra avatar qua khởi động lại/thiết bị khác. Bổ sung cách xóa thông tin CCCD đã lưu nếu người dùng cần; phải kiểm tra QR/camera trên thiết bị thật. Không khôi phục luồng NFC đã bỏ. | UI + Source; P2, cần thử thiết bị thật. |
| Offline/đồng bộ | Đã có Room, scheduler, worker cho các loại dữ liệu được hỗ trợ. | Người dùng khó biết mục nào còn chờ hoặc lỗi; thiếu trang trạng thái/thử lại. Gallery và stays không được quảng bá là offline đầy đủ khi chưa hỗ trợ. | Source; P2. Không xây lại toàn bộ offline sync. |
| Cài đặt/ngôn ngữ/chính sách | Có đổi theme, màn chính sách. | Ngôn ngữ bấm không làm gì; nút nạp dữ liệu mẫu xuất hiện ở màn người dùng; phiên bản gõ 1.0.0 khác versionName 1.0. Nhiều màn vẫn cố định nền trắng, cần kiểm tra dark mode; nội dung chính sách chưa phản ánh đầy đủ stack đang dùng. | UI + Source; P1 cho menu seed, P2 cho phần còn lại. |

P1: sai dữ liệu, thao tác có thể mất dữ liệu hoặc luồng quan trọng chưa chạy đúng. P2: thiếu vòng đời sử dụng/quản lý thường ngày. P3: tiện ích mở rộng, chỉ làm sau các luồng cốt lõi.

## 3. Thiết kế chức năng thư viện ảnh chung

### 3.1. Phạm vi và điểm vào

- Thêm menu **Thư viện ảnh** trong Hồ sơ; phụ đề **Ảnh từ các chuyến đi bạn được xem**. Giữ năm tab đáy và bố cục Home hiện tại.
- Tab Ảnh trong Trip Detail vẫn giữ ảnh của chuyến đang mở, có nút **Mở thư viện chung**. Dùng chung grid/viewer/chọn ảnh thay vì hai bộ code khác nhau.
- Thư viện có hai cách xem: **Tất cả ảnh** và **Album theo chuyến**. Album có tên chuyến, ảnh đại diện, số ảnh; bấm vào lọc đúng chuyến. Không tạo bản sao file chỉ để ảnh xuất hiện ở thư viện chung.
- Bản đầu quản lý ảnh gallery đã tải lên chuyến. Ảnh hoạt động là bước mở rộng tiếp theo, có nhãn nguồn và liên kết hoạt động. Không tự gom avatar, ảnh CCCD, ảnh nhà cung cấp khách sạn hay ảnh đánh giá vào cùng album rồi cho xóa như ảnh chuyến.
- Đây là thư viện TravelMate. Thêm ảnh sử dụng Photo Picker; xóa trong ứng dụng không xóa ảnh gốc của người dùng trên điện thoại.

### 3.2. Trải nghiệm bắt buộc

| Màn/trạng thái | Hành vi dự kiến | Điều kiện hoàn thành |
|---|---|---|
| Tất cả ảnh | Lưới thumbnail, nhóm theo ngày tải lên; hiện chuyến nguồn khi cần; lọc chuyến, sắp mới/cũ. | Mở được ảnh từ nhiều chuyến; ảnh không nhân đôi trong cùng thư viện do trùng nguồn đọc. |
| Album | Danh sách chuyến được xem, số ảnh và đại diện; album rỗng có lời hướng dẫn. | Mở album đưa đến đúng tập ảnh; có lối về thư viện. |
| Xem toàn màn hình | Vuốt trước/sau, chỉ số 3/24, pinch/double-tap zoom, đóng; toolbar Chi tiết/Chia sẻ/Tải về/Xóa tùy quyền. | Không đóng ảnh chỉ vì chạm vào ảnh; giữ đúng ảnh khi xoay; sau xóa chuyển ảnh kế tiếp, hết ảnh thì đóng viewer. |
| Thông tin ảnh | Chuyến, người tải nếu biết, thời điểm tải, chú thích, nguồn ảnh, kích thước/dung lượng nếu có. | Không đoán ngày chụp hoặc người tải đối với ảnh cũ thiếu dữ liệu. Có nút mở chuyến nguồn. |
| Chọn nhiều | Nhấn giữ hoặc nút Chọn; đánh dấu, hiện “Đã chọn N”; chọn tất cả ảnh đã tải của bộ lọc hiện tại. | Back thoát chọn trước khi rời màn. Ghi đúng phạm vi “đã tải”; không làm người dùng tưởng đã chọn cả dữ liệu chưa tải. |
| Thêm ảnh từ thư viện | Chọn chuyến có quyền thêm ảnh rồi mở Photo Picker; hiển thị kết quả từng ảnh. | Không có chuyến phù hợp thì hướng dẫn tạo/chọn chuyến. Hủy picker không thay dữ liệu. |
| Xóa | Xác nhận số ảnh và phạm vi ảnh bị xóa; trạng thái xử lý, kết quả thành công/thất bại từng ảnh. | Không xóa ngay khi chạm một icon nhỏ; không báo thành công khi chỉ gỡ URL mà file chưa được xử lý. |
| Tải/chia sẻ | Tải một ảnh hoặc chia sẻ các ảnh đã chọn; xử lý file trên IO, giới hạn lô hợp lý. | Không treo UI, không phát tán đường dẫn tạm không đọc được, có thông báo lỗi. Có thể bàn giao sau chức năng xem/chọn/xóa. |
| Rỗng/lỗi/mất quyền | Skeleton, album rỗng, lỗi thumbnail, lỗi mạng có Thử lại, chuyến bị xóa hoặc mất quyền. | Không nhầm lỗi mạng với không có ảnh; không tiếp tục hiện dữ liệu tài khoản trước sau đăng xuất/đổi tài khoản. |

Thùng rác/khôi phục là hạng mục P3, không hiển thị nút giả trong bản đầu. Bản đầu dùng xác nhận xóa vĩnh viễn rõ ràng. Nếu thêm thùng rác, phải triển khai trạng thái, khôi phục và cơ chế dọn thực tế; không hứa tự xóa sau 30 ngày khi app đóng nếu chưa có tác vụ phía server.

### 3.3. Dữ liệu ảnh và tương thích ảnh cũ

Hiện `Trip.galleryUrls: List<String>` chỉ lưu URL, thiếu người tải, ngày tải, storagePath và trạng thái. Đề xuất nguồn dữ liệu chuẩn là `trips/{tripId}/photos/{photoId}` để quản lý theo quyền của chuyến, không nhúng toàn bộ metadata ảnh trong tài liệu Trip.

Trường tối thiểu: `id`, `tripId`, `storagePath`, `url`, `thumbnailPath/url`, `uploadedBy`, `createdAt`, `fileName`, `mimeType`, `width`, `height`, `sizeBytes`, `caption`, `state`. Trường chưa biết để null. Khi mở rộng ảnh hoạt động mới thêm `source`/`activityId`; không làm thư viện đoán liên kết chỉ từ URL.

Chuyển dữ liệu theo lộ trình:

1. Adapter đọc được cả metadata mới và `galleryUrls` cũ; chống trùng bằng ID/đường dẫn ổn định trong chuyến.
2. Ảnh cũ ghi nhận là “Ảnh cũ — chưa có thời gian tải”, không lấy ngày tạo chuyến làm ngày chụp hoặc gán chủ chuyến làm người chụp.
3. Migration chạy nhiều lần không nhân bản, có checkpoint và báo cáo số ảnh chuyển/thất bại; không xóa file hoặc field cũ trong bước chuyển đầu tiên.
4. Trong thời gian còn hỗ trợ APK cũ, ghi/đồng bộ metadata và mảng URL tương thích trong cùng batch Firestore khi có thể. Xóa cũng phải xử lý cả hai cách biểu diễn để ảnh không tự xuất hiện lại từ fallback.
5. Chỉ ngừng đọc field cũ sau khi đã kiểm tra ảnh cũ, phiên bản app được hỗ trợ và có bản sao phục hồi dữ liệu.

### 3.4. Đọc thư viện chung và giới hạn tải

- Album lấy từ danh sách chuyến tài khoản được xem. Query ảnh phân trang theo chuyến; thư viện chung hợp nhất các nguồn có quyền, giữ cursor riêng của từng nguồn và thứ tự ổn định theo thời gian + ID.
- Không dùng một truy vấn collectionGroup không giới hạn rồi lọc quyền ở UI; phải chứng minh cách query khớp quyền Firestore và chỉ trả dữ liệu được phép.
- Bản đầu dùng các query theo chuyến, giới hạn đồng thời và tải từng trang; đánh giá chi phí với tài khoản nhiều chuyến trước khi bàn giao. Nếu cần một index tổng hợp để mở rộng, triển khai sau phép đo, không tạo fan-out metadata tới mọi thành viên ngay từ đầu.
- Mục tiêu ban đầu: thumbnail nhỏ cho grid, trang khoảng 30–60 ảnh, tối đa khoảng ba tác vụ ảnh đồng thời. Đây là giới hạn của ứng dụng để thử nghiệm, không phải tuyên bố hạn mức SDK.
- Metadata số ảnh/ảnh mới nhất của album giúp không phải tải mọi ảnh chỉ để vẽ danh sách album. Khi thiếu số chính xác phải ghi trạng thái đang tải, không hiển thị tổng giả.
- Giữ danh sách/cursor/vị trí cuộn khi vào viewer rồi Back. Chỉ giữ listener cần thiết khi đang xem; đóng/hủy khi rời màn hoặc đổi tài khoản.

### 3.5. Upload, xóa và dọn Storage

Firestore và Supabase Storage là hai hệ thống; thao tác qua cả hai không được coi như một transaction duy nhất.

- Cấp ID/path ổn định và ghi nhận thao tác trước khi upload. Chỉ công bố ảnh sẵn sàng khi file và metadata đã hoàn tất; giữ thông tin để xử lý file đã tải nhưng chưa ghi metadata.
- Xóa theo ID ảnh, kiểm tra quyền chủ chuyến/editor theo chính sách hiện có và đường dẫn thuộc ảnh/chuyến đó. Không nhận một URL bất kỳ từ UI rồi xóa file theo URL.
- Lưu trạng thái thao tác xóa bền vững, xử lý file gốc + thumbnail + metadata + tham chiếu URL cũ. File đã không tồn tại thì xử lý idempotent; lỗi giữa chừng cho phép thử lại mà không làm mất dấu thao tác.
- Không báo đã dọn file khi mới xóa metadata. Nếu một phần thất bại, hiển thị trạng thái và số ảnh còn cần xử lý. Việc app bị đóng giữa chừng phải có đường phục hồi khi mở lại.
- Thay ảnh bìa, xóa ảnh hoạt động, xóa review và xóa chuyến cũng cần quy tắc dọn file do app sở hữu. Không xóa ảnh remote của nhà cung cấp hoặc file đang được tham chiếu ở nơi khác.
- Nếu cần thao tác Storage tin cậy phía server, dùng Edge Function riêng cho media trên stack Supabase hiện có; không trộn vào gateway khách sạn và không yêu cầu Firebase Cloud Functions/Blaze. Đọc thư viện vẫn qua repository và Firestore; không đi qua Edge chỉ để tải mọi thumbnail.
- Chưa có lịch dọn server thì chỉ cam kết retry/đối soát khi được kích hoạt; không hứa app đóng vẫn tự dọn đúng giờ. Việc triển khai endpoint/rules cần được kiểm tra ở giai đoạn thực hiện.
- Đầu vào ảnh cần kiểm tra kích thước/định dạng, hướng EXIF, giới hạn lô, trùng URI trong cùng lần chọn, URI hết quyền và lỗi một phần. Giữ xử lý bitmap/IO ngoài UI.

## 4. Kế hoạch triển khai theo thứ tự

### Bước 0 — Chốt baseline và hợp đồng hành vi

Đã hoàn thành phần khảo sát trong tài liệu này. Khi bắt đầu code: sao lưu trạng thái đang làm việc và dữ liệu QA; lập danh sách nguồn ảnh/quyền xóa; thống nhất bản đầu thư viện như phần 3. Giữ các bản sửa QA trước, không reset/revert Home. Không mở rộng sang NFC, thanh toán hoặc thay nền tảng lưu trữ.

Đầu ra: ma trận hiện trạng, danh sách P1/P2/P3, hợp đồng xóa ảnh và dữ liệu thử tách biệt.

### Bước 1 — Sửa các điểm sai dữ liệu trước

1. Dùng cùng chính sách tiền tệ tại Chi tiêu tổng, ngân sách tháng, Trip Detail, Hồ sơ và context AI. Chưa có tỷ giá hợp lệ thì tách đơn vị; không nhân cố định hoặc cộng USD với VND. Không làm mất cấu hình ngân sách tháng cũ khi chuyển cách hiển thị.
2. Giữ phần thập phân ngân sách khi sửa chuyến; validation ngày/số; thống nhất trạng thái `completed/done/cancelled` và quy tắc trạng thái tự tính. Bản nháp chỉ khởi tạo một lần, thông báo nếu dữ liệu server thay đổi; Back có thay đổi cần xác nhận.
3. Sửa submit review chờ kết quả sau Loading; xử lý đăng nhập hết phiên. Loại review/rating giả khỏi luồng thật. Lỗi dịch vụ không được biến thành “chưa có đánh giá”.
4. Ẩn công cụ nạp seed khỏi bản người dùng, chỉ để trong môi trường phát triển.

Nghiệm thu: 100 USD + 1.000 VND không thành một tổng VND tự chế; sửa chuyến ngân sách 100,5 không thành 100; review không báo thiếu địa điểm chỉ vì Loading; bản release không có nút nạp mẫu.

### Bước 2 — Nền dữ liệu gallery và chuyển ảnh cũ

Thêm model/repository ảnh, mapper, phân trang, album summary và adapter `galleryUrls`. Bổ sung trạng thái upload/delete, quy tắc file do app sở hữu và xử lý ảnh cũ. Làm endpoint media/rules cần thiết trên môi trường thử; kiểm tra hai vai trò trước khi nối UI xóa nhiều. Chuẩn bị test migration lặp, dữ liệu thiếu và lỗi ghi file/metadata một phần.

Nghiệm thu: ảnh cũ vẫn mở được, chạy chuyển đổi lại không tăng số ảnh, metadata không bịa ngày/người tải, không cần đọc toàn bộ ảnh để mở album.

### Bước 3 — Thư viện chung và trình xem ảnh

Thêm route/menu Hồ sơ; hai tab Ảnh/Album; lọc chuyến; grid phân trang; viewer vuốt/zoom/thông tin; giữ vị trí cuộn và trạng thái khi xoay. Cho mở đúng chuyến từ ảnh. Dùng chung thành phần với tab Ảnh hiện có, không viết hai bộ điều khiển khác nhau.

Nghiệm thu: ảnh của ít nhất ba chuyến xuất hiện đúng nguồn, mở đúng ảnh ban đầu, vuốt không trùng/nhảy ảnh, Back không tải lại tất cả; album không có quyền không xuất hiện.

### Bước 4 — Quản lý ảnh thực sự

Thêm chọn nhiều/chọn tất cả đã tải, upload vào album được chọn, xác nhận xóa, tiến trình/kết quả từng ảnh, retry khi lỗi một phần. Hoàn thiện Storage cleanup và dọn khi xóa chuyến/review/đổi ảnh. Sau đó thêm tải về/chia sẻ; giữ trạng thái thao tác khi rời màn.

Nghiệm thu: chọn 5 ảnh, hủy xác nhận không thay đổi gì; xóa thật cập nhật cả library và album; 3 thành công/2 lỗi phải báo đúng và thử lại đúng 2 ảnh; mở lại không tái sinh ảnh từ `galleryUrls`; ảnh gốc trên máy vẫn còn.

### Bước 5 — Hoàn thiện quản lý chỗ ở và chi tiêu

- Chỗ ở đã lưu: bấm card để mở thông tin đã lưu, sửa ngày/khách/phòng/ghi chú, chống lưu trùng ngoài ý muốn. Nối cảnh báo trùng ngày/ngoài chuyến nếu có thay đổi liên quan. Giữ kết quả tìm kiếm/phân trang khi Back từ hotel detail; đồng bộ lại khi dữ liệu thực sự đổi.
- Tách rõ hai phạm vi: **shortlist** và **tự ghi nhận đã đặt bên ngoài**. Phạm vi thứ hai chỉ thực hiện sau khi chốt nghiệp vụ; nhãn phải là “Bạn đánh dấu đã đặt”, không phải xác nhận từ nhà cung cấp. Nếu làm liên kết lịch trình/chi tiêu thì tạo/xóa liên kết bằng ID ổn định, không ghi đúp khi lưu lại. Chưa làm `prebook → payment → book → cancel`.
- Chi tiêu: màn Xem tất cả có lọc tháng/chuyến/loại tiền/hạng mục, mở khoản chi để sửa, xác nhận xóa, thông báo lỗi; giữ cảnh báo ngân sách không trùng. Cảnh báo ngân sách tháng mở Chi tiêu tổng, cảnh báo chuyến mở đúng trip/tab.

Nghiệm thu: sửa ghi chú chỗ ở vẫn thấy khi mở lại; bấm khoản chi sửa được và tổng cập nhật đồng nhất; View all có dữ liệu thật/phân trang, không chỉ là nút trang trí.

### Bước 6 — Khám phá, đánh giá, yêu thích, lịch trình

- Lịch sử tìm kiếm thật: lưu theo tài khoản, chọn tìm lại, xóa từng mục/tất cả; không gọi API khi chỉ mở mục lịch sử. Làm rõ bộ lọc áp dụng local/online.
- Review: bản nháp bền qua xoay; chỉnh sửa review, tổng giới hạn ảnh qua nhiều đợt chọn; lỗi tải có retry; ảnh review theo cùng quy tắc cleanup.
- Yêu thích: resolve ID/snapshot theo dữ liệu tài khoản, không phụ thuộc việc máy đã mở địa điểm trước đó; thử trên máy sạch. Loading/error khác empty.
- Lịch trình: xác nhận xóa, phản hồi lỗi; chốt giờ cố định/linh hoạt trước khi mở khả năng tối ưu đổi thứ tự. Xem trước ảnh hưởng thời gian rồi mới áp dụng, không âm thầm đổi lịch.
- Thời tiết chuyến: tái sử dụng dữ liệu/dịch vụ đã có nếu phù hợp, ghi rõ thời gian cập nhật và khi ngày chuyến nằm ngoài khả năng dự báo; không hiển thị dự báo mẫu.

### Bước 7 — Hoàn thiện các chức năng dùng hằng ngày

- Thông báo: trạng thái tải/lỗi/rỗng, lọc chưa đọc/loại, xóa có xác nhận và phân trang; đích điều hướng rõ cho từng loại. Giữ worker nhắc chuyến hiện có; chỉ thêm thông báo hệ thống nếu đưa vào phạm vi, xử lý từ chối quyền và nhắc trễ đúng thực tế.
- AI: dữ liệu tiền đúng đơn vị, refresh context theo chuyến/khoản chi cần thiết; hiển thị dữ liệu chưa tải thay vì hiểu là chi 0; retry tin thất bại không nhân đôi, chặn gửi trùng. Lưu lịch sử theo tài khoản là P3. Giới hạn nút nổi trong vùng màn hình và giữ vị trí hợp lệ khi xoay.
- Hồ sơ: thử avatar qua lần mở/thiết bị khác; thêm xóa thông tin CCCD đã lưu có xác nhận nếu được chọn; QR kiểm tra bằng thiết bị thật.
- Cài đặt: version từ BuildConfig, Việt hóa nhãn đang trộn, bỏ mũi tên bấm được nếu chỉ có một ngôn ngữ; kiểm tra dark mode theo từng màn, sửa màu cố định cần thiết. Nội dung mô tả dịch vụ phải khớp stack hiện tại.
- Đồng bộ: màn trạng thái cho các loại dữ liệu đã hỗ trợ, mục đang chờ/thất bại và Thử lại. Dùng scheduler/worker hiện có; không tự bổ sung offline sync cho stays/gallery trong lượt hoàn thiện này.

### Bước 8 — Kiểm tra tổng thể và bàn giao

Chạy các ca ở phần 6 bằng QA riêng, bổ sung unit test đúng logic thay đổi và kiểm thử UI cho các luồng dễ hồi quy. Build debug/release có R8; đối chiếu lượt gọi API khi mở/Back/xoay; dọn dữ liệu QA. Bàn giao theo từng bước có ảnh/video, kết quả thực tế và giới hạn đã biết, không đợi gom thành một thay đổi rất lớn.

## 5. Cấu trúc triển khai vừa đủ

| Lớp | Thành phần dự kiến | Trách nhiệm |
|---|---|---|
| Domain | `MediaItem`, `MediaAlbum`, `MediaPage`, `MediaRepository`; chính sách tiền/trạng thái chuyến hiện có được dùng chung. | Dữ liệu và nghiệp vụ, không phụ thuộc Compose/Firebase DTO. |
| Data | Metadata source Firestore, file source Supabase, mapper, adapter ảnh cũ. | Query theo quyền, phân trang, chuyển dữ liệu và các trạng thái thao tác. |
| Nghiệp vụ nhiều bước | Upload/delete/đối soát media. Chỉ thêm use case khi thực sự phối hợp nhiều thao tác. | Nhất quán giữa file và metadata; không tạo một lớp chỉ để gọi lại từng hàm CRUD. |
| Presentation | `PhotoLibraryViewModel`, state album/lựa chọn/viewer, màn thư viện, thành phần grid/viewer dùng chung. | Hiển thị, sự kiện, vòng đời, navigation; không gọi Firestore/Storage trực tiếp trong Composable. |
| Backend cần thiết | Media Edge Function riêng nếu cần dọn file tin cậy/idempotent. | Xác nhận người dùng/quyền/phạm vi đường dẫn bằng cơ chế và thư viện hiện có. Không sửa gateway Nuitee để gánh nghiệp vụ ảnh. |

Refactor tại phần được thay đổi; giữ API tương thích trong thời gian chuyển đổi. Không viết lại toàn app, không đổi SDK bản đồ hoặc nền tảng database chỉ để làm thư viện ảnh.

## 6. Bộ ca nghiệm thu thủ công tối thiểu

| Mã | Ca thử | Kết quả yêu cầu |
|---|---|---|
| G01 | Mở Hồ sơ → Thư viện ảnh. | Tên mục rõ, có ảnh/album hoặc hướng dẫn rỗng. |
| G02 | Ba chuyến có ảnh, gồm chuyến đã qua. | Hiện đúng nguồn, không bỏ ảnh chuyến cũ. |
| G03 | Dữ liệu chỉ có galleryUrls cũ. | Mở được, không bịa thông tin, không trùng sau migration lặp. |
| G04 | Mở ảnh giữa lưới, vuốt/zoom/xoay/Back. | Giữ ảnh, chỉ số, mức truy cập và vị trí lưới hợp lý. |
| G05 | Chọn nhiều, đổi bộ lọc, bấm Back. | Phạm vi chọn rõ, Back thoát chế độ chọn; không xóa nhầm ảnh ngoài lọc. |
| G06 | Chọn xóa rồi Hủy. | Không đổi Firestore/Storage/ảnh gốc trên điện thoại. |
| G07 | Xóa một ảnh và một lô. | Cập nhật thư viện/album/viewer và dọn file theo cam kết. |
| G08 | Mất mạng/đóng app giữa upload hoặc delete. | Mở lại nhận diện thao tác chưa xong; retry không tạo ảnh/file trùng. |
| G09 | Lô ảnh có một URI lỗi hoặc đã hết quyền. | Những ảnh hợp lệ vẫn có kết quả rõ, không báo tất cả thành công giả. |
| G10 | Ảnh lớn, ảnh dọc EXIF, HEIC/PNG theo phạm vi hỗ trợ. | Hướng đúng, không crash/ANR; định dạng không hỗ trợ báo rõ. |
| G11 | Viewer/editor/owner; rời chuyến hoặc bị xóa quyền khi đang mở ảnh. | Nút và thao tác thực tế thống nhất; không giữ dữ liệu tài khoản trước. |
| G12 | Xóa chuyến có gallery/ảnh hoạt động/ảnh bìa; ảnh có tham chiếu chung. | Không còn tham chiếu treo; không xóa file đang dùng hợp lệ ở nơi khác. |
| G13 | 500 ảnh/20 chuyến; mở rồi cuộn vài trang. | Có phân trang, không decode mọi ảnh gốc hoặc mở listener vô hạn; đo số đọc trước khi chốt giới hạn. |
| E01 | 100 USD + 1.000 VND tại Home/Trip/global/Profile/AI. | Cùng chính sách tiền tệ, không có ba tổng khác nhau. |
| E02 | Xem tất cả → sửa/xóa khoản chi → quay lại. | Tổng/bộ lọc/biểu đồ đúng; lỗi có phản hồi. |
| T01 | Sửa ngân sách 100,5 và trạng thái; xoay/back/máy khác cập nhật. | Không mất thập phân/bản nháp, trạng thái nhất quán. |
| T02 | Rút ngắn ngày chuyến có hoạt động và stay. | Cảnh báo đúng và xử lý các liên kết theo lựa chọn rõ ràng. |
| S01 | Lưu hotel → mở lại → sửa ghi chú/ngày → Back từ tìm kiếm. | Dữ liệu giữ được; danh sách/bộ lọc/trang đã tải không mất vô cớ. |
| S02 | Nếu bật tự ghi nhận đã đặt bên ngoài: lưu lại hai lần. | Không sinh đúp chi tiêu/check-in; không giả xác nhận nhà cung cấp. |
| R01 | Submit review gặp Loading, lỗi mạng, thiếu địa điểm. | Chờ đúng dữ liệu, không kẹt loading; pending và đã đăng được phân biệt. |
| R02 | Chưa có review thật và lỗi dịch vụ review. | Hai trạng thái khác nhau; không sinh người/nhận xét mẫu. |
| F01 | Lưu yêu thích rồi dùng thiết bị/môi trường cache sạch. | Địa điểm vẫn xuất hiện hoặc có trạng thái tải/lỗi theo từng ID. |
| N01 | Thông báo chuyến, ngân sách tháng, địa điểm; lọc/xóa/đọc. | Mở đúng đích, không vòng tải vô hạn, trạng thái đọc không bị đặt lại. |
| A01 | Thêm chi tiêu rồi hỏi AI; gửi lỗi rồi thử lại. | Context cập nhật và đúng đơn vị, không nhân đôi tin. |
| X01 | Tìm gần đây, tải lại chuyến sau lỗi, dark mode/font lớn. | Thao tác làm đúng điều nhãn nói; không nút bấm rỗng, không mất chữ/nút chính. |
| Q01 | QR CCCD trên điện thoại thật: quyền camera, mã sai, mã đúng, hủy và lưu. | Chỉ QR; không yêu cầu NFC; dữ liệu lưu/không lưu đúng lựa chọn. |

Chỉ xác nhận “đạt” sau khi đã thực hiện ca tương ứng. Các số test/build trong báo cáo QA trước là baseline tham khảo, không phải kết quả của các tính năng chưa triển khai trong kế hoạch này.

## 7. Những phần để sau hoặc ngoài phạm vi

- Chưa làm đặt phòng/thanh toán/hủy giao dịch với nhà cung cấp.
- Thùng rác ảnh, chỉnh sửa ảnh/cắt/lọc màu, video, album tùy ý, sao lưu mọi ảnh trên điện thoại, nhận diện nội dung ảnh: không phải điều kiện hoàn thành thư viện chuyến đi bản đầu.
- Xuất CSV/PDF chi tiêu, lịch sử chat bền vững và thông báo hệ thống là phần mở rộng có thể tách sau, không giả là chức năng đã có.
- Không nâng cấp SDK hoặc thay backend hàng loạt trong cùng đợt với gallery.

## 8. Bằng chứng mã nguồn chính

Đường dẫn bên dưới tính từ `app/src/main/java/com/example/travelmate/`; số dòng theo thời điểm rà soát.

| Bằng chứng | Vị trí |
|---|---|
| Chưa có route thư viện riêng; Hồ sơ chưa có menu thư viện | `ui/navigation/Screen.kt`, `ui/screen/ProfileScreen.kt` |
| Ảnh chỉ là mảng URL | `domain/model/Trip.kt:27` |
| Grid, xóa trực tiếp từng ảnh | `ui/screen/TripDetailScreen.kt:674`, `:758` |
| Viewer chỉ nhận một URL, bấm ảnh để đóng | `ui/screen/components/CommonComponents.kt:70` |
| Upload và xóa ảnh; lỗi xóa chưa phát ra state | `ui/viewmodel/TripDetailViewModel.kt:350`, `:427` |
| Xóa chỉ arrayRemove; Storage service mới có upload | `data/repository/TripRepositoryImpl.kt:644`, `data/remote/SupabaseService.kt` |
| Tỷ giá global và tỷ giá riêng ở hàng giao dịch | `ui/viewmodel/ExpenseViewModel.kt:165`, `ui/screen/ExpenseScreen.kt:202` |
| View all chưa nối | `ui/screen/ExpenseScreen.kt:173` |
| Ngân sách sửa chuyến bị ép Int | `ui/screen/EditTripScreen.kt:76` |
| Nhánh đánh giá sinh mẫu | `ui/viewmodel/DestinationDetailViewModel.kt:147` |
| Review submit lấy Loading đầu tiên | `ui/viewmodel/ReviewViewModel.kt:72` |
| Lịch sử tìm kiếm mẫu | `ui/screen/ExploreScreen.kt:66` |
| Cộng lẫn tiền cho AI | `ui/viewmodel/ChatViewModel.kt:118` |
| Chỉ shortlist; không liên kết lịch trình/expense | `data/repository/StayRepositoryImpl.kt:60` |
| Dialog chỗ ở chưa có nơi gọi | `ui/screen/StayAlertDialogs.kt:30` và tìm tham chiếu `StayAlertDialog(` chỉ thấy định nghĩa |
| Bảo vệ hoạt động có giờ trong tối ưu | `ui/viewmodel/TripOptimizationViewModel.kt:76` |
| Nhắc chuyến trong app đã có, chu kỳ sáu giờ | `worker/TripReminderWorker.kt` |
| Ngôn ngữ callback rỗng, seed menu, version gõ cứng | `ui/screen/SettingsScreen.kt`; build thực tế `app/build.gradle.kts:34` |

Bằng chứng UI của lượt này: `app/build/feature-review-20261220/`, gồm XML Home/Hồ sơ/Cài đặt/Chi tiêu, `settings.png`, `language-after-tap.xml`. Các XML Hồ sơ có dữ liệu cá nhân, chỉ dùng tại workspace, không đưa nguyên nội dung vào báo cáo bàn giao công khai.

Tài liệu nền tảng đã đối chiếu cho kế hoạch: [Android Photo Picker](https://developer.android.com/training/data-storage/shared/photo-picker) cho việc chọn đúng ảnh người dùng cấp quyền; [Firestore query cursors](https://firebase.google.com/docs/firestore/query-data/query-cursors) cho việc tải dữ liệu theo trang. Đây là căn cứ cho phương án, không phải tính năng đã được tích hợp thêm trong lượt rà soát.
