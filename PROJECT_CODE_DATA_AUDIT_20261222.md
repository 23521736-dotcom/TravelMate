# Rà soát cấu trúc và tính toàn vẹn dữ liệu TravelMate — 22/12/2026

Phạm vi là ứng dụng Android đang dùng trong workspace, Room, Firestore, Supabase Storage và gateway khách sạn. Mốc Git gốc là `2e481c2`, kèm các thay đổi hiện có từ đợt triển khai trước. Đợt này thực hiện kiểm tra, tái hiện lỗi và lập kế hoạch. Các luồng sản phẩm vẫn ở phiên bản đang được rà soát.

## 1. Kết luận ưu tiên

**Có lỗi mất dữ liệu đã tái hiện trên Firestore.** Mở chuyến QA, chỉ đổi tên và lưu qua ứng dụng. Tên mới, chủ chuyến và ngân sách 100.5 USD còn đúng, nhưng trường bổ sung do máy chủ lưu biến mất. `TripRepositoryImpl.updateTrip()` ghi nguyên tài liệu bằng `set(trip)`. Worker đồng bộ cũng dùng cách ghi này. Đây là ca tái hiện mất một trường ngoài model đang cài, còn việc đè ảnh hoặc lịch trình do hai người sửa cùng lúc là rủi ro theo đường ghi và cần ca kiểm thử riêng.

Cấu trúc đã có Compose, ViewModel, repository, Hilt và mapper Room. Vấn đề tập trung ở các điểm giao giữa các lớp và các luồng cùng ghi một dữ liệu. `TripRepositoryImpl` gần 900 dòng gộp cache, đồng bộ, chuyến đi, lịch trình, chi tiêu, thành viên, ảnh và nhật ký. `TripDetailScreen` gần 1.000 dòng xử lý nhiều tab, biểu mẫu, picker và hộp thoại. Cần ổn định hợp đồng ghi dữ liệu trước rồi tách theo trách nhiệm.

## 2. Bản đồ lưu trữ và các quan hệ cần giữ

| Phần | Nơi lưu hiện tại | Quan hệ và điều kiện kiểm tra |
|---|---|---|
| Tài khoản, hồ sơ, avatar, CCCD | Firebase Auth, Firestore `users/{uid}`, bản hồ sơ DataStore, file avatar Supabase | UID là gốc. URL avatar dùng trong hồ sơ và các bản sao tên/ảnh tại thành viên, review. Dữ liệu QR cần phạm vi riêng theo UID và trạng thái xác nhận lưu. |
| Chuyến đi, thành viên và chia sẻ | `trips/{tripId}`, `tripMembers/{tripId}/members/{uid}`, `userTrips/{uid}/trips/{tripId}`, `inviteCodes`, `shareTokens`, cache Room | Mỗi chuyến có đúng một chủ đang tham gia. Thành viên đang tham gia có chỉ mục tương ứng. Chuyển chủ, tham gia, rời và xóa cần giữ các bản ghi liên quan khớp nhau. |
| Lịch trình và bản đồ | Mảng `itinerary` trong chuyến, hoạt động có ID, địa chỉ và tọa độ. Goong tính đường theo nhu cầu | Sửa thông tin chuyến phải giữ lịch trình mới nhất. Mỗi hoạt động cần giữ ID và ngày của nó. Địa điểm có thể dùng khi bộ nhớ đệm tìm kiếm hết hạn. |
| Chi tiêu, ngân sách | `expenses/{expenseId}`, `budgets/{uid}/months/{month}` theo triển khai repository, Room cho chi tiêu | Khoản chi giữ `userId`, `tripId` hoặc phạm vi cá nhân, loại tiền, ngày và ID. Ngân sách tháng theo tài khoản. Tổng từng loại tiền cần giống nhau giữa các màn. |
| Lưu trú | `trips/{tripId}/stays/{stayId}` và Nuitee gateway cho kết quả, giá, review | Bản lưu có `tripId`, `placeId`, snapshot khách sạn, ngày, khách, phòng và ghi chú. Phạm vi hiện tại là shortlist. Các liên kết check-in/chi phí đặt phòng là nghiệp vụ riêng nếu được yêu cầu. |
| Ảnh chuyến, bìa, ảnh hoạt động | `trips/{tripId}/photos/{photoId}`, mảng `galleryUrls` tương thích, Supabase Storage và hàng chờ URI theo UID trên máy | Metadata, file và thumbnail cần nhất quán. Xóa ảnh phải xét các tham chiếu bìa/hoạt động. Dữ liệu cũ thiếu metadata vẫn đọc được. |
| Địa điểm, yêu thích, lịch sử tìm kiếm | Firestore, Room, cache provider Goong/Geoapify, `users.wishlistIds`, DataStore theo UID | ID cần đi kèm nguồn. Yêu thích phải mở được khi máy không có cache tìm kiếm. Lịch sử của mỗi tài khoản độc lập. |
| Review | `reviews/{destinationId}/items/{reviewId}`, `user_reviews/{uid}/items/{reviewId}`, Room và ảnh Supabase | Cùng review ID, tác giả và địa điểm ở hai nơi. Sửa/xóa cần đối soát cùng ảnh và thay đổi còn chờ. |
| Thông báo, nhật ký, đồng bộ, AI | `notifications/{uid}/items/{id}`, `tripLogs/{tripId}/logs`, WorkManager/Room, hội thoại trong ViewModel | Thông báo có đích chuyến, địa điểm hoặc chi tiêu. Nhật ký phản ánh thao tác thành công. AI lấy context theo phiên và tình trạng dữ liệu. |

## 3. Các vấn đề theo cụm

| Mức | Phát hiện và trạng thái | Nơi xử lý |
|---|---|---|
| P0 | **Tái hiện:** đổi tên chuyến làm rơi trường bổ sung. Cùng đường ghi có thể đè `galleryUrls`, lịch trình, chủ, mã chia sẻ hoặc trường phiên bản mới nếu snapshot bị cũ. | `TripRepositoryImpl.kt:302`, `NetworkSyncWorker.kt:189`, `EditTripScreen.kt:340` |
| P0 | **Rủi ro theo mã:** repository và worker đều có thể gửi cùng thao tác. Cả hai đánh dấu SYNCED theo ID, thiếu kiểm tra phiên bản. Xóa bản PENDING_CREATE chỉ xóa Room, trong khi write có thể đã được Firestore hoặc worker nhận. Cần kiểm chứng tạo → xóa nhanh, sửa hai lần và sửa khi tài khoản đổi. | `TripRepositoryImpl.kt:93,302,327,492,516,541`, `NetworkSyncWorker.kt:37` |
| P0 | **Rủi ro theo mã:** đọc từ cache, đọc từng chuyến lỗi hoặc callback cũ đều có thể tạo danh sách thiếu trước khi reconcile. Hàm reconcile có xóa hàng đã SYNCED. Chi tiết chuyến đọc cache theo ID. Khi cập nhật chuyến cộng tác, `toEntity` mặc định phạm vi cache bằng chủ chuyến thay vì tài khoản đang xem. Cần ca thử Editor, đổi tài khoản và kết quả đến sai thứ tự. | `TripRepositoryImpl.kt:156,251,302,577,611`, `TripDao.kt:21`, `TripMapper.kt:39`, `ExpenseDao.kt:55` |
| P0 | **Đã xác nhận qua bản rules triển khai ngày 22/12:** rules cho phép rộng với tài khoản đã đăng nhập. Cần đưa rules/indexes vào quản lý phiên bản và kiểm thử quyền server. Chuyển chủ có batch tốt, nhưng cần kiểm tra vai trò và chủ cũ bằng dữ liệu mới nhất. Hồ sơ QR đang cập nhật theo bản User đầy đủ và nhánh lỗi vẫn trả Success sau khi lưu máy, thiếu dấu hiệu chờ đáng tin cậy. | `TripRepositoryImpl.kt:706,720`, `AuthRepositoryImpl.kt:511`, `firestore-deployed.rules` trong bằng chứng QA |
| P0 | **Rủi ro theo mã:** khoản chi được sửa giữ nguyên tác giả gốc, nhưng worker chọn hàng chờ theo `Expense.userId`. Nếu Editor được phép sửa khoản chi người khác, một lần ghi lỗi có thể để thao tác nằm ở hàng chờ của tác giả thay vì tài khoản đã sửa. Cần tách UID người thực hiện khỏi tác giả khoản chi, hoặc quy định rõ chỉ tác giả được sửa/xóa. | `AddExpenseViewModel.kt:64`, `NetworkSyncWorker.kt:125`, `TripDetailScreen.kt:396` |
| P1 | **Rủi ro theo mã:** thêm/sửa hoạt động có transaction. Toggle/xóa còn đọc rồi ghi cả itinerary. Cần dùng cùng đường cập nhật và xác minh ID/ngày khi người khác đổi lịch. Tối ưu đã có so sánh snapshot, nên giữ lại khi tách lớp. | `TripRepositoryImpl.kt:71,408,442,468` |
| P1 | **Rủi ro theo mã:** xóa chuyến dọn nhiều bước giữa Storage và Firestore. Thiếu trạng thái xóa trên máy chủ để chặn ảnh/chi tiêu/stay mới trong lúc dọn. Firestore và Storage không có transaction chung. Cần lưu ý định, thử lại có thể lặp và kiểm tra phần còn sót. | `TripRepositoryImpl.kt:376`, `FirestoreMediaRepository.kt:125,155` |
| P1 | **Rủi ro theo mã:** gallery vừa có metadata và `galleryUrls`. Lượt xóa xét file còn được tham chiếu trên snapshot đọc trước thao tác. Cursor dựa vào document đã đọc, nếu document bị xóa sẽ bắt đầu lại trang đầu. Cần kiểm tra cập nhật đồng thời, cursor ổn định và dọn thumbnail ảnh cũ. | `FirestoreMediaRepository.kt:72,155`, `PhotoLibraryViewModel.kt:86` |
| P1 | **Rủi ro theo mã:** sửa stay theo ID sẽ tạo lại bản ghi nếu ID đã bị xóa từ nơi khác. Tạo mới dùng ID mới theo mỗi lần lưu, thiếu khóa chống lặp đối với cùng request. Sau khi đổi lịch chuyến, stay ngoài ngày chỉ được cảnh báo và giữ lại để người dùng chỉnh. | `StayRepositoryImpl.kt:41`, `StayViewModel.kt:92`, `EditTripScreen.kt:260` |
| P1 | **Rủi ro theo mã:** review lưu hai bản Firestore bằng batch, nhưng file ảnh và hàng chờ không cùng vòng đời. Upload ảnh xong rồi app bị đóng trước khi lưu review có thể để file mồ côi. Xóa review và đồng bộ chỉnh sửa chạy đua có thể khôi phục review. Avatar sửa thành công không đảm bảo mọi bản sao tên/ảnh đã cập nhật. | `ReviewRepositoryImpl.kt:83,103,141`, `ReviewViewModel.kt:107`, `NetworkSyncWorker.kt:76`, `AuthRepositoryImpl.kt:392` |
| P1 | **Rủi ro theo mã:** phân trang thông báo kết hợp trang mới nhất từ listener và các trang đã tải. Cần kiểm tra thông báo bị trượt khỏi hoặc lọt vào khoảng giữa khi có bản mới. Thông báo cũ dẫn tới chuyến đã xóa phải có UI rõ. Cần xác nhận ngân sách và cờ đã báo thay đổi đồng bộ theo tháng. | `NotificationViewModel.kt`, `NotificationRepositoryImpl.kt`, `ExpenseViewModel.kt` |
| P1 | **Rủi ro theo mã:** ID có nguồn ngoài cần tồn tại khi restart/xóa cache. Trạng thái lưu offline hiện dùng DAO, cần kiểm tra trường hợp địa điểm chưa có hàng Room. API key xuất hiện trong chuỗi URL bản đồ tại UI và mạng dùng log BODY. Gateway demo có cấu hình public. Đưa cấu hình/log về một nơi, đo quota, xác định cách gọi theo môi trường. | `DestinationRepositoryImpl.kt:64,267`, `DestinationDetailScreen.kt:729`, `NetworkModule.kt:67`, `supabase/config.toml` |
| P2 | **Cấu trúc:** domain chứa annotation Firestore và kiểu chat từ lớp data. Một số ViewModel gọi DAO/mapper trực tiếp. Điều hướng toàn ứng dụng tập trung ở một file. Repo đang theo dõi hơn 5.500 file trong node_modules. Đây là việc tách theo biên nghiệp vụ và dọn dependency sau khi khóa hành vi. | `domain/model/Trip.kt`, `domain/repository/ChatRepository.kt`, `ReviewViewModel.kt`, `NavGraph.kt`, Git index |

## 4. Kế hoạch theo thứ tự triển khai

| Đợt | Việc cụ thể | Tiêu chí nghiệm thu |
|---|---|---|
| 0. Mốc và dữ liệu mẫu | Chốt APK/debug và release, lưu thống kê dữ liệu hiện có theo tập QA, giữ schemas Room và ảnh mẫu cũ. Lập bảng nguồn chuẩn và trường do mỗi chức năng sở hữu. | Mọi ca có dữ liệu đầu vào, kết quả mong đợi, cách kiểm tra Firestore/Room/Storage và dọn lại. |
| 1. Ghi chuyến và lịch trình | Tách patch thông tin, patch ảnh bìa, chỉnh ngày và thay đổi hoạt động. Giữ trường ngoài phạm vi. Chỉnh ngày có kiểm tra snapshot/version. Gom toggle/xóa vào transaction đang có. Dùng một repo để ghi gallery, rà các hàm addGalleryPhoto/deleteGalleryPhoto cũ trước khi bỏ. | Tái hiện trên phải đổi tên mà giữ trường bổ sung, ảnh, lịch trình và quan hệ. Hai chỉnh sửa độc lập đều tồn tại. Cùng sửa một trường có kết quả xung đột rõ ràng. |
| 2. Room và WorkManager | Chọn một đường sở hữu thao tác đồng bộ. Theo dõi ID thao tác, phiên bản và UID người thực hiện tách khỏi chủ hoặc tác giả bản ghi. Phân biệt đã lưu trên máy, đã lên server, thất bại và xung đột. Chỉ reconcile xóa hàng khi tập kết quả là đầy đủ và đã xác nhận. | Offline → kill app → mở lại → online. Tạo/sửa/xóa cùng ID không hồi sinh. Đổi tài khoản không đọc hoặc gửi hàng chờ của phiên trước. Snapshot cache hoặc đọc một chuyến thất bại không làm mất bản cache còn hợp lệ. |
| 3. Thành viên, quy tắc dữ liệu, QR | Định nghĩa quy tắc owner/editor/viewer cho từng tập dữ liệu, kiểm tra batch join/rời/chuyển chủ. Chuyển dữ liệu QR sang đường ghi riêng theo UID. Kiểm thử trên Firebase Emulator Suite hoặc môi trường thử với hai tài khoản. | Từng vai trò có quyền đúng ở dữ liệu chính và các bản ghi liên quan. Luôn đúng một owner. Tách trạng thái QR lưu máy và lưu server. Chạy test rules trước triển khai. |
| 4. Ảnh/review và xóa chuyến | Dùng trạng thái máy chủ để khóa thêm dữ liệu vào chuyến đang xóa. Dọn từng bước có thể tiếp tục, giữ ảnh còn tham chiếu. Ổn định cursor ảnh, đồng bộ mảng tương thích theo lộ trình, thêm đối soát bỏ sót metadata/file. Kiểm tra review và avatar khi dừng giữa upload và lưu. | Lỗi giữa chừng có thể thử lại đúng thao tác. Không file rác vì xóa chuyến bình thường, ảnh bìa hiện có vẫn đọc được và ảnh gốc điện thoại nguyên vẹn. Xóa review xử lý hai bản, hàng chờ và file. |
| 5. Chỗ ở, tiền, địa điểm, thông báo | Tách tạo/sửa stay, chống tạo trùng cùng thao tác và từ chối sửa bản đã xóa. Cố định phạm vi tiền và quan hệ tripId. Lưu snapshot địa điểm tối thiểu kèm nguồn/ID khi cần. Kiểm tra cursor thông báo và đích đã mất. | Restart vẫn mở được bản đã lưu, ngày/số khách/tiền không mất. Sửa chi tiêu giữ ID. Cuộn thông báo trong khi có bản mới không mất hoặc trùng bản ghi. |
| 6. Làm gọn theo cấu trúc | Tách `TripRepositoryImpl` theo trip, itinerary, thành viên và expense. Dùng chung đường ghi cho worker. Tách phần Firestore mapper khỏi domain từng nhóm. Chia màn chuyến theo tab/biểu mẫu, giữ cùng route. Gom cấu hình API. Dọn node_modules khỏi Git trong thay đổi riêng có lockfile và quy trình cài lại. | Cùng luồng sử dụng, test hồi quy qua cửa vào cũ. Domain không nhận kiểu SDK ở các nhóm đã chuyển. Mỗi lớp có trách nhiệm cụ thể và không phát sinh wrapper chỉ gọi lại một hàm. |
| 7. Nghiệm thu bản phát hành | Chạy JVM, Compose, Room migration, Firebase Emulator Suite, QA hai thiết bị và smoke APK R8. Đối chiếu dữ liệu trước/sau hành động, theo dõi API bằng bộ đếm không chứa khóa. | Mọi ca P0/P1 trọng yếu có log và dữ liệu đối chiếu. Bản R8 mở được và vào feature chính. Dọn fixtures thành công và giữ màn Home chạy bình thường. |

Triển khai đợt 1 và 2 trước khi tách giao diện. Kiểm tra bản ghi cũ bằng báo cáo chỉ đọc gồm quan hệ thiếu, nhiều owner, media thiếu một phía và review lệch. Chỉ sửa các bản ghi có bằng chứng nguồn chuẩn, với dry-run và thao tác có thể chạy lặp. Batch được dùng cho các ghi cùng thành công hoặc cùng thất bại. Transaction phù hợp khi quyết định ghi dựa trên nội dung mới nhất của tài liệu. Luồng offline cần xử lý riêng vì Firestore có cơ chế cache và đồng bộ write sau khi kết nối lại. [Transactions and batched writes](https://firebase.google.com/docs/firestore/manage-data/transactions) · [Access data offline](https://firebase.google.com/docs/firestore/manage-data/enable-offline)

## 5. Kết quả kiểm thử hôm nay

| Ca | Kết quả thực tế | Bằng chứng |
|---|---|---|
| Build | Build mới Debug, APK kiểm thử và Release/R8 thành công. | `build.log` |
| JVM theo cấu hình mặc định | 89 ca, 88 đạt, 1 ca khách sạn live được chạy riêng, 0 lỗi. | `jvm-summary.json` |
| Android trên Pixel 9 | 38/38 đạt, gồm 2 ca Goong live. Kiểm thử hồi quy Home, chuyến đi, chi tiêu, ảnh, thông báo, Room và điều hướng. | `android-suite.log` |
| Goong live | 2/2 đạt. Kiểm tra response REST, tái sử dụng cache, dựng bản đồ và dựng lại Activity. | `android-suite.log` |
| Gateway khách sạn live | 1/1 đạt. Tìm khách sạn, chi tiết, ảnh, review và báo giá USD qua gateway hiện tại. | `hotel-live.log` |
| Release R8 mở app | Vào Home đủ 4 mục điều hướng khi dùng phiên và cache có sẵn, tiến trình còn chạy, 0 crash của app. Đã cài lại debug và bật lại mạng sau lượt thử. | `r8-runtime-confirmed.json`, `r8-repeat-home-4.xml` |
| Đổi tên một chuyến qua UI | **Lỗi:** trường bổ sung `qaPreserveField` từ có thành mất. Tên mới và ngân sách 100.5 USD đúng, UID chủ giữ nguyên. | `whole-document-overwrite.json` |
| Lưu sửa chuyến khi mất mạng | Sau khi bấm Lưu, nút bị vô hiệu trong lúc chờ và màn sửa vẫn mở. Firestore còn tên cũ lúc offline. Sau khi bật lại mạng, server nhận đúng tên mới. | `offline-save-control.json`, XML và log thao tác QA |
| Tạo khoản chi và mở lại | 12.50 USD hiển thị đúng, còn 88 USD so với ngân sách 100.5 USD. Firestore có một khoản chi đúng UID/tripId. Giao diện còn thấy sau force-stop và mở lại app. | `relations-before-delete.json`, `qa-delete-result.json` |
| Rà mẫu dữ liệu đang dùng | Đọc kiểm kê 3 chỉ mục chuyến của tài khoản đang thử. Cả 3 mở được root và membership JOINED, vai trò của tài khoản khớp trường chủ. 3 stay trong các chuyến có đủ tripId và placeId. Mẫu này không có ảnh. | `production-relations-sample.json` |
| Quy tắc Firestore | Đọc cấu hình đang triển khai, xác nhận quyền đọc/ghi rộng theo điều kiện đăng nhập. | `firestore-deployed.rules` |
| Dọn dữ liệu thử | Chuyến, chỉ mục và thành viên trả 404. Khoản chi và nhật ký liên quan còn 0. | `qa-delete-result.json` |

Bằng chứng kỹ thuật lưu trong `app/build/project-audit-20261222/`. Đọc dữ liệu hiện có chỉ lấy các trường cần đối chiếu liên kết và xuất số đếm. Thao tác ghi và xóa dùng chuyến QA riêng. Kết quả mẫu chỉ đại diện cho tài khoản và các bản ghi được kiểm tra. Các trường hợp ảnh, chỗ ở và thông báo kiểm chứng trong đợt 20/12 được ghi riêng ở [báo cáo triển khai trước](FEATURE_IMPLEMENTATION_REPORT_20261220.md).


## 6. Ma trận kiểm thử cho các đợt sửa tiếp theo

| Ca | Thao tác | Đối chiếu bắt buộc |
|---|---|---|
| T01 | Thiết bị A đổi tên, B thêm ảnh hoặc hoạt động trước khi A lưu. | Một tên mới, tình trạng album/lịch trình của B còn nguyên, field ngoài model còn nguyên. |
| T02 | A đổi thứ tự, B đánh dấu xong hoặc xóa hoạt động cùng ngày. | Không khôi phục hoạt động đã xóa. Nếu snapshot đã cũ, yêu cầu tải lại thay vì ghi đè. |
| T03 | Thu ngắn chuyến có 3 ngày, trong đó ngày cuối có hoạt động và stay. | Thông báo chính xác tác động. Không âm thầm cập nhật check-in hoặc xóa stay. |
| S01 | Tạo/cập nhật/xóa trong lúc offline, đóng app ở các mốc trước/sau khi bấm lưu. | Hàng chờ bền, trạng thái đúng, có thể nối lại và không trùng ID. |
| S02 | Tạo rồi xóa ngay khi reconnect. Thực hiện hai cập nhật liền nhau cho cùng ID. | Bản đã xóa không hồi sinh. Chỉ phiên bản mới được xác nhận đồng bộ. |
| S03 | Firestore trả cache rỗng, hoặc lỗi một chuyến trong danh sách. | Các chuyến đã lưu còn nguyên. Cache chỉ bị loại khi đã xác nhận không còn quyền hoặc tài liệu đã xóa. |
| U01 | A là chủ, B được tham gia và đổi Editor → Viewer → bị xóa quyền. | Root, danh sách member, chỉ mục theo UID và quyền đọc/ghi khớp. Kiểm thử server bằng dữ liệu giả lập riêng. |
| U02 | Chuyển chủ trong lúc thiết bị cũ còn bản cache. | Chỉ một owner, chủ cũ không ghi đè lại root. Không xuất hiện dữ liệu B ở phiên A. |
| U03 | Quét QR mẫu trên thiết bị thật, lưu lúc mất mạng rồi đổi tài khoản. | Phản hồi chỉ đúng trạng thái lưu. UID khác không thấy dữ liệu cũ. Kiểm tra chỉ QR, cấp/từ chối quyền camera. |
| M01 | Tải 5 ảnh, 2 ảnh lỗi, đóng app và thử lại. | Thành công/thất bại đúng từng ảnh, không trùng metadata hoặc file. |
| M02 | Đổi ảnh bìa hoặc đính kèm lại ảnh trong lúc album đang xóa ảnh. | File còn tham chiếu hợp lệ vẫn mở được. Ý định xóa có thể kiểm tra và hoàn tất. |
| M03 | Xóa chuyến có ảnh, chi tiêu, chỗ ở, nhiều member và log. Chèn lỗi từng giai đoạn. | Sau retry không còn root, chỉ mục con, tài liệu phụ và file không tham chiếu. |
| H01 | Bấm lưu shortlist lặp, sửa trên hai thiết bị rồi thử lưu một bản đã xóa. | Retry một yêu cầu không nhân bản. Sửa cùng ID và báo bản đã mất. |
| E01 | Tạo/sửa 12.50 USD, thêm 1000 VND, xem lại sau restart và kiểm tra ngân sách tháng. | Số lẻ, loại tiền, tripId, tác giả và thông báo ngân sách đúng. |
| P01 | Yêu thích địa điểm Goong/Geoapify và mở trên phiên có cache trống. | Giữ định danh nguồn, mở đúng địa điểm hoặc hiển thị rõ trạng thái lỗi/thông tin đã lưu. |
| R01 | Chỉnh sửa review có ảnh khi mạng chập chờn, sau đó xóa. | Hai bản cùng ID và nội dung. Hàng chờ, file và UI khớp trạng thái thật. |
| N01 | Có hơn 40 thông báo, cuộn trang khi máy chủ thêm/xóa thông báo. | Không bỏ sót hoặc trùng ID. Link chuyến đã xóa có phản hồi phù hợp. |
| A01 | Đổi tài khoản và đặt câu hỏi AI khi dữ liệu đang tải hoặc offline. | Context chỉ thuộc tài khoản hiện tại, không đưa dữ liệu định danh ngoài tính năng. Thử lại không nhân đôi tin. |
| B01 | Nâng cấp Room từ các schema còn hỗ trợ và chạy APK R8 sau nâng cấp. | Các hàng đang chờ và bản ghi chủ chốt còn nguyên. Home và các luồng đọc/ghi mở bình thường. |

Các luồng có tác động bên ngoài và không nằm trong ca xác minh hôm nay gồm gửi chia sẻ, đăng review thật, đổi vai trò tài khoản thật, quét CCCD vật lý và đặt phòng. Cần môi trường thử riêng cho các ca đa tài khoản và quy tắc truy cập. Danh sách trên là tiêu chí cho đợt sửa, không phải kết quả đã chạy.




