# Stays backend without Firebase Cloud Functions

> Cập nhật 15/12/2026: đã xác định project hiện có ở trạng thái INACTIVE, gửi yêu cầu khôi phục và kiểm tra lại ACTIVE_HEALTHY. DNS đã hoạt động; `nuitee-gateway` đã cập nhật lên version 5. Các kết quả live và hướng dẫn nghiệm thu nằm ở phần cuối tài liệu. Không đổi gói dịch vụ hoặc triển khai đặt phòng/thanh toán thật.

The Android app no longer calls Firebase Cloud Functions for the stays flow.

- Hotel search, hotel details, reviews, and rate lookup go through the Supabase Edge Function `nuitee-gateway`.
- Trip stay shortlist data remains in Firestore and is read/written with the Firebase Android SDK.
- Firebase Authentication remains the source of the signed-in user.

## Deploy the Nuitee gateway (Windows)

The Supabase project already configured by the app is `rbugosbyvqdhlmxmucuz`.

1. Install the Supabase CLI. On Windows with Scoop:

   ```powershell
   scoop bucket add supabase https://github.com/supabase/scoop-bucket.git
   scoop install supabase
   ```

2. From the repository root, sign in and link the existing project:

   ```powershell
   cd C:\Users\PC\AndroidStudioProjects\TravelMate
   supabase login
   supabase link --project-ref rbugosbyvqdhlmxmucuz
   ```

3. In the Supabase Dashboard, open **Edge Function Secrets** and create `NUITEE_API_KEY` with the Nuitee sandbox key. Do not add this value to Android, Git, or a committed `.env` file.

4. Deploy the gateway:

   ```powershell
   supabase functions deploy nuitee-gateway --no-verify-jwt
   supabase functions list --project-ref rbugosbyvqdhlmxmucuz
   ```

   `--no-verify-jwt` is required because this gateway is configured as a public function for the current demo flow. The function only accepts the four hotel actions implemented in `supabase/functions/nuitee-gateway/index.ts`.

5. Build and run the Android app. Its Supabase URL and publishable key come from the existing app configuration; Nuitee requests now target `/functions/v1/nuitee-gateway`.

## Firestore stays

Shortlist operations use `trips/{tripId}/stays/{stayId}` and `tripMembers/{tripId}/members/{uid}` directly from Android. Reads use the server source. The app checks for a joined trip member before reading or changing stays. If Firestore rules reject a request, the Firebase Console's current Firestore rules must allow the signed-in app to access those paths; merge the needed rules into the existing ruleset rather than replacing unrelated application rules.

## Verify

- `supabase functions list --project-ref rbugosbyvqdhlmxmucuz` shows `nuitee-gateway`.
- In Android, the “Tìm chỗ ở” screen returns hotel data instead of a missing-function error.
- Saving a hotel adds a `shortlist` document under the trip's `stays` subcollection; deleting it removes that document.

This does not implement prebook, payment, book, or cancellation.

## Báo cáo hoàn thiện Stays ngày 15/12/2026

### Nguyên nhân và xử lý backend thực tế

- Trước xử lý, hostname project trả NXDOMAIN từ máy và DNS công khai. API quản trị xác nhận đúng project `rbugosbyvqdhlmxmucuz` có trạng thái INACTIVE, không phải danh sách khách sạn rỗng.
- CLI có credential hợp lệ lưu trên máy nhưng lệnh quản trị gặp lỗi transport. Đã dùng phiên CLI đó với kết nối HTTPS tin cậy của Windows để đọc trạng thái và khôi phục đúng project hiện có. Không tắt TLS, không đổi gói, không tạo project mới.
- Project đi qua COMING_UP/RESTORING và trở lại ACTIVE_HEALTHY; DNS phân giải được.
- Đã sao lưu mã function đang chạy vào artifact build cục bộ, kiểm tra bundle không ghi thay đổi trước, rồi deploy `nuitee-gateway` version 5. Secret NUITEE_API_KEY đã có sẵn, không thay hoặc in giá trị key.
- Health check GET `.../functions/v1/nuitee-gateway?health=1` trả `status=configured, version=2`. Đây là version giao thức health, khác version triển khai function 5. Health chỉ xác nhận cấu hình secret có mặt; request tìm kiếm thật mới xác nhận kết nối Nuitee.
- Gateway hỗ trợ offset, timeout và lỗi có code/source/requestId/upstreamStatus. Lỗi upstream 404 không còn bị nhầm thành thiếu function. Payload sai trả INVALID_REQUEST/400.
- Trường `childrenAges` trong hợp đồng app→gateway được đổi sang `children` khi gửi occupancy tới Nuitee. Không gửi nhầm tên trường tuổi trẻ em.
- Riêng rates trả HTTP 200 với error code 2001 được chuẩn hóa thành `data=[]`, `status=NO_AVAILABILITY`. Những lỗi khác không bị chuyển thành “không có kết quả”.

### Các phần ứng dụng đã thay đổi

| Phần | Hành vi |
| --- | --- |
| Cấu hình | `SUPABASE_URL` trong local.properties, mặc định project hiện có; Storage và gateway cùng dùng URL/key cấu hình. Thay cấu hình cần build/cài lại APK |
| Kết nối gateway | Client riêng có timeout, không ghi body/header key, không tự redirect/retry |
| Dữ liệu | Phân biệt response sai với danh sách rỗng; tách sao và điểm đánh giá; nhận hotelImages; đọc mã loại theo danh mục Nuitee, giữ unknown nếu chưa biết |
| Tìm kiếm | Ưu tiên tọa độ lưu trên Trip, sau đó tra cứu điểm đến; có đổi mốc qua Goong hoặc nhấn giữ bản đồ và xác nhận |
| Điều kiện lưu trú | Chỉnh nhận/trả phòng dạng yyyy-MM-dd, số phòng, người lớn mỗi phòng, tuổi trẻ em và tiền tệ; không tự đổi ngày chuyến đi |
| Giới hạn nhóm | 1–8 phòng, 1–8 người lớn/phòng, tổng tối đa 32 khách. Có trẻ em hiện hỗ trợ một phòng; nhiều phòng không tự phân bổ trẻ sai |
| Danh sách | Phân trang 20 khách sạn/lượt; tải thêm theo yêu cầu; lọc loại/điểm/sao/tổng giá; sắp xếp gần/giá/đánh giá trong phần đã tải |
| Giá | Bấm kiểm tra cho tối đa 20 khách sạn đã tải. Giá tổng cùng điều kiện và tiền tệ; chưa có giá không hiển thị 0 hoặc tự coi là hết phòng |
| Tính tổng offer | Ưu tiên offerRetailRate hợp lệ; nếu thiếu thì chỉ cộng các rate khi đủ số tiền, cùng tiền tệ. Không cộng lẫn USD/VND hoặc lấy giá một phòng làm tổng nhiều phòng |
| Bản đồ | Marker đánh số; chọn marker hiện thẻ chỗ ở để mở chi tiết; kéo/zoom không tự tìm lại; thiếu tọa độ vẫn có trong danh sách |
| Chi tiết | Tải riêng nội dung/đánh giá/giá; có gallery ảnh và xem ảnh lớn; lỗi đánh giá không chặn thông tin. Hạn hủy giữ múi giờ provider, không tự gọi là giờ khách sạn |
| Shortlist | Giữ ngày/khách/phòng từ phiên tìm kiếm, tuổi trẻ em và thông tin liên hệ; lưu tọa độ lên Firestore; OWNER/EDITOR mới sửa/xóa trong app |
| Phạm vi | Shortlist vẫn không có mã đặt phòng/thanh toán thật, không tự ghi giá tham khảo thành khoản chi. Không thêm offline sync cho Stays |

### Cache và số request

- Cache RAM tối đa 64 mục: danh sách 5 phút, chi tiết 30 phút, đánh giá 10 phút, rates 30 giây. Không lưu giá vào disk cache.
- Khóa cache theo truy vấn/phân trang, hoặc đầy đủ ngày/khách/phòng/tiền tệ/quốc tịch của báo giá. Request trùng được gộp bằng mutex; lỗi không được cache.
- Nút tìm lại chủ động bỏ qua cache tìm kiếm. Đổi List/Map, lọc/sắp xếp đã tải không gọi lại Nuitee.
- Báo giá hiển thị thời điểm cập nhật. Kiểm tra lại không có giá sẽ bỏ báo giá cũ của những khách sạn đã yêu cầu.
- Các lựa chọn tìm kiếm được chia sẻ giữa search/detail/save trong một phiên app, có giới hạn 16 chuyến đi; không được coi là dữ liệu đã lưu vĩnh viễn trước khi lưu shortlist.

### Kết quả kiểm tra thực tế

- Health: HTTP thành công, configured.
- Tìm quanh Chùa Một Cột, 3 km, limit 3: nhận 3 khách sạn thật, gồm Peridot Grand Luxury Boutique Hotel, The Oriental Jade Hotel, Meliá Hanoi; có ảnh, tọa độ, sao và điểm đánh giá.
- Trang tiếp theo offset 3/limit 2: HTTP 200, nhận 2 kết quả.
- Chi tiết: nhận mô tả, ảnh, địa chỉ, tiện nghi, sao và tọa độ.
- Đánh giá: nhận 10 mục cho khách sạn kiểm tra.
- Rates 3 khách sạn, 2 người lớn, tiền tệ USD và ngày tương lai: nhận giá cho 2 khách sạn, có nhiều offer.
- Cùng truy vấn với tiền tệ VND: nhận giá cho 2 khách sạn, offer ghi đúng VND. Đã đối chiếu publishable key cấu hình trong app khớp key của project, không in hoặc thay key.
- Một request có trẻ em trả NO_AVAILABILITY; đây là kết quả theo điều kiện cụ thể, không chứng minh mọi cấu hình có trẻ em đều không có phòng.
- Payload radius không hợp lệ và action không hỗ trợ: HTTP 400; đã kiểm tra lỗi có code INVALID_REQUEST/source gateway.
- Kiểm thử cục bộ: 58 test không mạng và 1 test live đều đạt trong lượt chạy. Test live dùng chính NuiteeEdgeClient/mapper/client Retrofit của app, xác nhận danh sách/chi tiết/đánh giá/giá; không phải bằng chứng nghiệm thu giao diện Android.
- Test live chỉ chạy khi đặt biến môi trường `HOTEL_LIVE=true`; chạy mặc định sẽ skip test live, không tự dùng quota. Chỉ nên bật khi cần kiểm tra tích hợp.
- Lượt kiểm tra mặc định sau cùng: 58 test đạt, 1 live test skip có chủ đích, không có failure. Bằng chứng lượt live đã đạt được giữ trong `app/build/reports/hotel-live-verified.xml` (artifact build có thể mất khi clean).
- Bản chốt cuối: unit test và assembleDebug/assembleRelease thành công; release chạy R8/shrink resources, build hoàn thành trong 5 phút 18 giây. APK instrumentation cũng đã build thành công trong lượt kiểm tra trước. Release là APK unsigned, chưa phát hành. Bản cài thử: `app/build/outputs/apk/debug/app-debug.apk`.

### Hướng dẫn kiểm tra trên app

1. Cài APK mới, đăng nhập và mở chuyến đi có điểm đến Hà Nội. Vào Lưu trú → Tìm chỗ ở: phải thấy danh sách, không còn lỗi hostname Supabase.
2. Chọn mốc tìm kiếm hoặc nhấn giữ bản đồ, xác nhận tìm quanh điểm đó. Đổi phạm vi 3/5/10 km và kiểm tra nhãn khu vực.
3. Chỉnh ngày tương lai, phòng/người lớn/tuổi trẻ em/tiền tệ. Thử ngày quá khứ, ngày trả trước ngày nhận, tuổi không hợp lệ: phải chặn và có giải thích.
4. Bấm kiểm tra giá. Kiểm tra nhãn tổng giá, thời điểm cập nhật, số phòng/khách. Chưa có giá không được hiện 0 đ. Giá USD phải ghi USD, không gắn nhãn VND.
5. Thử lọc loại/đánh giá/sao/giá và sắp xếp. Bộ lọc chỉ áp dụng cho phần đã tải; tải thêm để có thêm dữ liệu. Nếu chưa có báo giá, vẫn có thể bấm kiểm tra giá cho khách sạn đã tải.
6. Chuyển List/Map, chọn marker, mở chi tiết đúng khách sạn. Khách sạn thiếu tọa độ vẫn có trong danh sách. Nhấn ảnh để xem lớn; cuộn gallery.
7. Kiểm tra chi tiết vẫn hiện nếu phần review hoặc rates bị lỗi. Điều kiện hoàn/hủy và thời gian do provider trả về phải đọc rõ.
8. Lưu shortlist, kiểm tra ngày lưu trú theo lựa chọn tìm kiếm và tuổi trẻ em. Quay lại chuyến đi/mở lại app để xác nhận dữ liệu Firestore. Thử tài khoản VIEWER không được sửa/xóa.
9. Ngắt mạng rồi tìm lại; phải báo lỗi dịch vụ, không biến lỗi thành danh sách rỗng. Không tự tạo booking, trừ tiền hoặc khoản chi.

### Giới hạn nghiệm thu

- Chưa thực hiện thao tác ghi shortlist bằng tài khoản người dùng thật trong lượt này; cần kiểm tra cả Firestore rules trên project đang chạy. Kiểm tra role trong app không thay thế rules phía server.
- Chưa nghiệm thu đầy đủ giao diện Android, marker/tuyến Goong của màn hình mới trên máy thật. Test JVM live đã xác nhận backend và cách app đọc dữ liệu.
- Danh sách Nuitee không bảo đảm mọi nhà nghỉ/homestay nhỏ đều có dữ liệu; không hứa có đủ ảnh/review/giá cho mọi nơi.
- Chưa triển khai lọc theo danh mục tiện nghi đầy đủ hoặc hoàn/hủy trên toàn bộ kho kết quả; điều kiện hoàn/hủy được hiển thị tại báo giá. Không giả bộ lọc toàn kho từ dữ liệu một trang.
- Sandbox chỉ phục vụ kiểm thử theo quyền/quota tài khoản. Không đổi sang production hoặc triển khai prebook/payment/book/cancel.
- Free project có thể lại bị pause khi không hoạt động; trước buổi demo cần kiểm tra trạng thái. Không tạo tác vụ gọi định kỳ để giữ project hoạt động trong phần này.

### Tài liệu đối chiếu

- https://docs.nuitee.com/reference/get_data-hotels
- https://docs.nuitee.com/reference/get_data-hoteltypes
- https://docs.nuitee.com/docs/hotel-rates-api-json-data-structure
- https://docs.nuitee.com/docs/step-2-requesting-room-rates
- https://supabase.com/docs/reference/api/v1-restore-a-project
- https://supabase.com/changelog/33720-deploy-and-update-edge-functions-using-the-management-api
