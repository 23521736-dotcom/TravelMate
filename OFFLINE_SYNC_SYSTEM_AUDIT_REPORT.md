# BÁO CÁO RÀ SOÁT HỆ THỐNG TRAVELMATE

Ngày rà soát: 16/11/2026  
Nhánh: `fix-offline-sync`  
Commit hiện tại: `7b9910e` (`fix loi dong boj offline sync`)  
Remote: `origin/fix-offline-sync` đã đồng bộ với commit hiện tại.

## 1. Phạm vi báo cáo

Báo cáo này kiểm kê phần việc bắt đầu từ giai đoạn triển khai Offline Sync đến bản hiện tại. Mốc so sánh là commit `e2130c8` và trạng thái cuối là `7b9910e`.

Phạm vi thay đổi gồm 55 file, khoảng 4.120 dòng thêm và 370 dòng xóa. Hai commit chính:

- `dc8d772` — tạo nền tảng Room offline, WorkManager, nén ảnh và luồng CCCD.
- `7b9910e` — hoàn thiện outbox/reconcile, migration Room, sửa crash startup/Home, tối ưu R8 và bổ sung test.

Các nhóm được rà soát:

1. Room Database và migration.
2. Offline Sync cho chuyến đi, chi tiêu và đánh giá.
3. WorkManager/Hilt Worker.
4. Địa điểm lưu ngoại tuyến.
5. Nén ảnh và bộ sưu tập chuyến đi.
6. Startup, Navigation, RAM và R8.
7. Nhận diện/lưu CCCD bằng QR và NFC.
8. Test, artifact và các giới hạn còn lại.

## 2. Kết luận tổng quan

Hệ thống hiện tại đã qua được lỗi nghiêm trọng từng làm app thoát khi Home bắt đầu tải. Room đã được nâng lên version 6, database cũ được migration không mất dữ liệu, app mở ổn định trên emulator và không còn lỗi integrity hash.

Mức hoàn thiện theo mô-đun:

| Mô-đun | Trạng thái | Kết luận |
|---|---|---|
| Room schema/migration | Hoàn thành và đã test | Hỗ trợ nâng từ v2, v3, v4 và hai biến thể v5 lên v6. |
| Offline Trip | Cơ bản hoàn thành | Create/update/delete có outbox, retry và server reconciliation. |
| Offline Expense | Cơ bản hoàn thành | Create/update/delete có outbox, retry và reconciliation. |
| Offline Review | Hoàn thành một phần | Create và ảnh tạm hoạt động; update/delete và hiển thị review pending offline chưa đầy đủ. |
| WorkManager | Hoạt động | Unique work, network constraint, exponential backoff, Hilt injection. |
| Saved Places | Hoàn thành một phần | Metadata xem offline; ảnh vẫn phụ thuộc URL/cache mạng. |
| Nén ảnh | Hoạt động | Decode giảm mẫu, RGB_565, resize và xử lý tuần tự. |
| Startup/Home crash | Đã sửa và kiểm chứng | Không còn Room FATAL; app sống sau nhiều cold-start. |
| QR CCCD | Parser đã có | QR được nhận diện và parse, nhưng UI hiện bắt buộc NFC trước khi cho lưu. |
| NFC CCCD | Thử nghiệm | Không tương đương VNeID và chưa được chứng minh trên CCCD thật. |
| Release build | Chưa xác nhận | Môi trường Gradle bị lỗi chứng chỉ PKIX khi tải dependency release. |
| Thiết bị thật | Chưa xác nhận cuối | Kiểm thử cuối hiện mới thực hiện trên emulator. |

## 3. Room Database và migration

### 3.1. Schema hiện tại

`AppDatabase` hiện ở version 6, export schema được bật. Các entity:

- `DestinationEntity`
- `WeatherForecastEntity`
- `TripEntity`
- `ReviewEntity`
- `ExpenseEntity`

Các DAO tương ứng đã được đăng ký qua Hilt trong `DatabaseModule`.

### 3.2. Dữ liệu offline bổ sung

- `DestinationEntity.isSavedOffline`: đánh dấu địa điểm người dùng chủ động lưu.
- `TripEntity.syncStatus`: trạng thái outbox của chuyến đi.
- `TripEntity.cachedForUserId`: tài khoản đã cache chuyến đi, hỗ trợ chuyến đi được chia sẻ.
- `ReviewEntity.syncStatus`: trạng thái đồng bộ đánh giá.
- `ReviewEntity.localImageUris`: file ảnh nội bộ chưa upload xong.
- `ExpenseEntity.syncStatus`: trạng thái đồng bộ chi tiêu.
- `SyncStatus`: `SYNCED`, `PENDING_CREATE`, `PENDING_UPDATE`, `PENDING_DELETE`.

Type converter dùng `kotlinx.serialization` cho danh sách chuỗi, dự báo, lịch trình và trạng thái sync. Converter có fallback an toàn về danh sách rỗng hoặc `SYNCED` khi dữ liệu cũ không parse được.

### 3.3. Chuỗi migration

- `MIGRATION_2_3`: thêm dữ liệu Wikipedia và bảng `weather_forecasts`.
- `MIGRATION_3_4`: thêm `isSavedOffline`, đồng thời tạo `trips`, `reviews`, `expenses`.
- `MIGRATION_4_5`: thêm `cachedForUserId` và backfill bằng `userId`.
- `MIGRATION_5_6`: chuẩn hóa hai biến thể schema v5 của `isSavedOffline`.

Migration 5→6 được thêm sau khi tái hiện crash:

```text
Room cannot verify the data integrity
Expected identity hash: bf39b8c...
Found: 7b4ec14e...
```

Database v5 cũ tạo `isSavedOffline INTEGER NOT NULL DEFAULT 0`, trong khi APK sau đó vẫn mang version 5 nhưng kỳ vọng cột không có default. Version 6 tạo lại riêng bảng `destinations`, sao chép toàn bộ dữ liệu và giữ nguyên `isSavedOffline`.

Không dùng `fallbackToDestructiveMigration`, vì vậy dữ liệu offline không bị xóa để che lỗi schema.

### 3.4. Schema export và test

Schema đã lưu:

- `app/schemas/com.example.travelmate.data.local.AppDatabase/5.json`
- `app/schemas/com.example.travelmate.data.local.AppDatabase/6.json`

Instrumentation test mở database từ năm fixture:

- v2
- v3
- v4
- v5 hiện tại
- v5 legacy có `DEFAULT 0`

Sau migration, test xác nhận:

- `PRAGMA user_version = 6`
- Dữ liệu địa điểm còn nguyên.
- Cờ lưu offline còn nguyên.
- Các bảng bắt buộc tồn tại.
- `cachedForUserId` của chuyến đi được backfill đúng.

Kết quả: `OK (1 test)`, một test bao phủ cả năm fixture.

## 4. Offline Sync cho Trip

### 4.1. Ghi local-first

Các thao tác tạo, cập nhật và xóa chuyến đi đều ghi Room trước:

- Tạo mới: `PENDING_CREATE`.
- Cập nhật: giữ `PENDING_CREATE` nếu bản ghi chưa từng lên server, nếu không dùng `PENDING_UPDATE`.
- Xóa: nếu bản ghi chỉ tồn tại local thì xóa ngay; nếu đã có remote thì chuyển `PENDING_DELETE` và ẩn khỏi UI.

Repository vẫn thử ghi Firestore ngay khi có thể. Nếu online thành công, trạng thái chuyển `SYNCED`; nếu lỗi mạng, thao tác vẫn được coi là thành công ở local và WorkManager tiếp tục xử lý.

### 4.2. Đọc local-first và reconcile

`getUserTrips` phát dữ liệu từ Room để UI có dữ liệu ngay, đồng thời lắng nghe Firestore.

`TripDao.reconcileRemoteTrips` có nguyên tắc:

- Remote chỉ ghi đè bản local khi local đang `SYNCED`.
- Bản ghi pending local không bị snapshot server cũ ghi đè.
- Chỉ xóa những cache `SYNCED` không còn trên server.
- `PENDING_DELETE` không xuất hiện trong danh sách UI.

`cachedForUserId` tách tài khoản cache khỏi chủ sở hữu chuyến đi, tránh lẫn danh sách giữa người dùng và hỗ trợ trip được chia sẻ.

### 4.3. Tạo trip remote

Worker tạo đồng bộ các tài liệu:

- `trips/{tripId}`
- member chủ sở hữu
- `userTrips/{userId}/trips/{tripId}`
- invite code
- share token

Các thao tác dùng ID ổn định và `set`, nhờ đó retry có tính idempotent tốt hơn.

### 4.4. Xóa trip remote

Worker xóa:

- invite code/share token
- member và userTrips tương ứng
- expenses
- trip logs
- document chuyến đi

## 5. Offline Sync cho Expense

Expense hỗ trợ create/update/delete local-first giống Trip.

- `ExpenseDao` có Flow theo trip và theo user.
- `PENDING_DELETE` bị lọc khỏi UI.
- Snapshot remote chỉ cập nhật hàng local đang `SYNCED`.
- Reconcile xóa cache synced không còn trên server nhưng bảo toàn pending mutation.
- Worker upsert/xóa expense trên Firestore và cập nhật trạng thái Room.

Home sử dụng cache expense để tính tổng chi tiêu, Trip Detail sử dụng cache theo trip.

## 6. Offline Sync cho Review và ảnh

### 6.1. Phần đã làm

- Ảnh được nén tuần tự.
- Mỗi ảnh nén được lưu tạm trong `filesDir/offline_images/` trước khi upload.
- Ảnh upload thành công được xóa khỏi bộ nhớ nội bộ.
- Ảnh upload thất bại giữ URI `file://` trong `localImageUris`.
- Review được lưu `PENDING_CREATE` nếu upload ảnh hoặc ghi Firestore thất bại.
- Worker upload từng ảnh còn thiếu.
- Sau mỗi ảnh thành công, danh sách URL/URI được cập nhật ngay vào Room để retry không upload lại ảnh đã hoàn thành.
- Khi tất cả ảnh và review remote thành công, local row chuyển `SYNCED`.

### 6.2. Phần chưa đầy đủ

- Worker chỉ xử lý review `PENDING_CREATE`.
- Chưa có outbox update/delete review.
- Danh sách review trên màn hình đọc từ Firestore, chưa hợp nhất review pending trong Room; khi offline, review vừa tạo có thể chưa xuất hiện cho đến khi sync xong.
- Khi không lấy được user, `submitReviewWithUris` thoát nhưng chưa reset `isLoading`.
- Khi địa điểm chưa có cache, `getDestinationById(...).first()` có thể nhận `Loading` thay vì chờ kết quả cuối.

## 7. WorkManager và Hilt Worker

### 7.1. Cấu hình

- `work-runtime-ktx` và `hilt-work` đã được thêm.
- `TravelMateApp` implements `Configuration.Provider` và cấp `HiltWorkerFactory`.
- Default `WorkManagerInitializer` bị loại khỏi manifest để tránh khởi tạo hai lần.
- Worker không còn được enqueue vô điều kiện trong `Application.onCreate`.

### 7.2. Scheduler

`OfflineSyncScheduler` tạo one-time work với:

- `NetworkType.CONNECTED`
- Exponential backoff 15 giây
- Unique work name `travelmate_offline_sync`
- `ExistingWorkPolicy.KEEP`

Ưu điểm: nhiều thao tác local liên tiếp không tạo hàng loạt worker trùng.

Giới hạn: có một race nhỏ nếu mutation mới được ghi đúng lúc worker đang chạy; lệnh enqueue mới có thể bị `KEEP` bỏ qua trong khi worker đã đọc xong nhóm dữ liệu đó. Bản ghi vẫn còn pending nhưng có thể phải chờ một lần enqueue khác.

### 7.3. Chính sách retry

- Bất kỳ nhóm nào sync thất bại khiến worker trả `Result.retry()`.
- Exception bất ngờ cũng trả retry.
- Các bản ghi thành công được đánh dấu/xóa độc lập, vì vậy retry không phải làm lại toàn bộ dữ liệu.

## 8. Địa điểm lưu ngoại tuyến

### 8.1. Phần đã hoàn thành

- Nút Download/DownloadDone trên Destination Detail.
- `toggleSaveOffline()` cập nhật Room.
- Home có danh sách ngang “Địa điểm đã lưu (Ngoại tuyến)”.
- Plan Trip ưu tiên danh sách địa điểm đã lưu.
- Destination mapper giữ cờ `isSavedOffline` giữa entity và domain model.
- Trạng thái này bị loại khỏi Firestore model bằng `@Exclude`.

### 8.2. Giới hạn

Đây mới là lưu metadata offline. `coverImage` và `imageUrls` vẫn là URL mạng; nếu Coil chưa cache ảnh thì ảnh có thể không hiển thị khi mất mạng.

Plan Trip có lỗi logic fallback:

```kotlin
destinationRepository.getDestinations().first()
```

Flow này phát `Loading` trước, nên khi không có Saved Places, danh sách fallback có thể không được nạp. Cần dùng `first { it !is NetworkResult.Loading }`.

## 9. Nén ảnh và gallery

`ImageCompressor` thực hiện:

- Đọc kích thước bằng `inJustDecodeBounds`.
- Tính `inSampleSize` theo lũy thừa 2.
- Decode bằng `RGB_565`.
- Resize tối đa 1024 px cho review, 1200 px cho gallery.
- JPEG quality 80.
- Xử lý ảnh tuần tự để tránh nhiều bitmap cùng tồn tại.
- Recycle bitmap sau nén.

`TripDetailViewModel.addPhotosWithUris` chờ upload và cập nhật gallery hoàn tất từng ảnh, sau đó tải lại trip.

Giới hạn còn lại:

- Gallery chưa có outbox offline; upload gallery vẫn cần mạng.
- Chưa xử lý EXIF orientation, nên ảnh từ một số camera có thể bị xoay.
- Gọi `System.gc()` thủ công sau mỗi ảnh không được khuyến nghị và có thể gây pause.
- Chưa có test stress với ảnh rất lớn hoặc nhiều ảnh liên tiếp trên máy 3–4 GB RAM.

## 10. Startup, Navigation và RAM

### 10.1. Các lỗi đã sửa

- NavHost luôn nằm trong cây Compose; Splash chỉ phủ lên khi kiểm tra session.
- Dùng một `AuthViewModel` do Activity sở hữu và truyền xuống NavGraph/MainContainer.
- Loại bỏ enqueue Offline Sync khi app vừa mở.
- Loại bỏ `android:largeHeap="true"`.
- Loại bỏ lần `HomeViewModel.refreshData()` trùng trong `HomeScreen`.
- Theo dõi/cancel riêng job Saved Destinations.

### 10.2. R8 và kích thước APK

- Debug bật shrinking để giảm code RSS trên máy RAM thấp.
- Release bật minify và shrink resources.
- Giữ model Firestore, annotation Retrofit, Room implementation và Firebase/ML Kit registrar constructor.
- Debug giữ tên/dòng và Kotlin runtime cần cho instrumentation.

Artifact hiện tại:

- APK: 27.455.105 byte, tương đương 26,18 MiB.
- 3 file DEX.
- DEX chưa nén: 26,41 MiB.
- DEX nén: 10,96 MiB.

### 10.3. Kết quả runtime

Đã cài đè APK v6 lên database v5 từng làm app crash, không clear data.

- Migration thật hoàn thành, header SQLite cho thấy user version 6.
- App qua Home và sống sau 30 giây.
- Cold-start lần hai khoảng 3 giây và tiếp tục sống sau 20 giây.
- Không còn `FATAL EXCEPTION`, Room mismatch hoặc Firebase/ML Kit registrar error.
- RAM quan sát được khoảng 113–129 MB PSS và 223–232 MB RSS tùy thời điểm.

## 11. CCCD QR/NFC

### 11.1. QR parser đã làm

`CccdUtils.parseCccdQr`:

- Đọc định dạng 7 trường phân cách bằng `|`.
- Kiểm tra số CCCD có 12 chữ số.
- Kiểm tra ngày sinh/ngày cấp hợp lệ, không dùng date lenient.
- Từ chối ngày cấp trước ngày sinh hoặc ngày cấp trong tương lai.
- Chuẩn hóa ngày sinh cho BAC/MRZ.
- Tính ngày hết hạn theo các mốc tuổi 25/40/60.

Unit test có:

- Payload hợp lệ.
- Số CCCD sai định dạng.
- Ngày không tồn tại.
- Ngày cấp trước ngày sinh.

### 11.2. Camera và ML Kit

- Xin quyền camera bằng Activity Result API.
- CameraX Preview + ImageAnalysis.
- Chỉ quét QR code.
- Dùng `STRATEGY_KEEP_ONLY_LATEST`.
- ML Kit barcode scanner.
- Haptic feedback khi nhận mã.
- R8 keep rule đã sửa lỗi registrar constructor.

### 11.3. NFC hiện tại

Sau khi đọc QR, UI luôn chuyển sang bước NFC. `CccdChipReader` dùng JMRTD/Scuba, thử BAC và đọc DG1, sau đó so khớp số giấy tờ/ngày sinh với QR.

Điểm cần hiểu đúng:

- Đây không phải tích hợp VNeID.
- Không có xác thực chữ ký/chứng thư chính thức như một hệ thống định danh quốc gia.
- Họ tên, giới tính và địa chỉ trong kết quả vẫn lấy từ QR; chip chỉ được dùng để so số giấy tờ/ngày sinh.
- Khả năng tương thích thực tế với CCCD Việt Nam chưa được kiểm chứng trên thiết bị/thẻ thật.

### 11.4. Lưu thông tin CCCD

Các trường được thêm vào `User`:

- `cccdNumber`
- `cccdFullName`
- `cccdDob`
- `cccdGender`
- `cccdAddress`
- `cccdReadAt`
- `isCccdChipRead`

Thông tin được ghi Firestore và Preference DataStore, sau đó hiển thị trên Profile.

Vấn đề quan trọng:

1. Yêu cầu cuối của sản phẩm là chỉ quét QR và lưu thông tin, nhưng màn hình hiện bắt buộc NFC trước khi cho lưu. Vì vậy chức năng chưa đúng yêu cầu QR-only.
2. Nếu Firestore ghi lỗi, repository vẫn lưu local và trả `Success`, nhưng không tạo pending sync/retry. Người dùng có thể thấy “đã lưu” dù dữ liệu chưa lên server.
3. Tên `isCccdChipRead` và nhãn Profile vẫn khẳng định “đã đọc chip”, không phù hợp nếu chuyển về QR-only.
4. Camera executor và ML Kit scanner chưa được shutdown/close rõ ràng khi Composable rời màn hình.

## 12. Test và kiểm chứng

### 12.1. Đã chạy thành công

- `compileDebugKotlin`
- `compileDebugAndroidTestKotlin`
- `assembleDebug`
- `assembleDebugAndroidTest`
- `testDebugUnitTest`
- Manual instrumentation migration test qua ADB
- Cold-start trên database thật sau migration

Kết quả unit test:

- `ExampleUnitTest`: 1 pass.
- `CccdUtilsTest`: 2 pass.
- Tổng: 3 pass, 0 failure, 0 error.

### 12.2. Chưa có test tự động

- Offline Trip create/update/delete với network chuyển trạng thái thật.
- Offline Expense create/update/delete.
- Worker retry/backoff và race khi enqueue.
- Review upload nhiều ảnh, resume từng phần và dọn file.
- Server snapshot không ghi đè pending mutation.
- Multi-account local cache/privacy.
- CameraX/ML Kit end-to-end.
- NFC trên CCCD thật.
- Ảnh lớn/nhiều ảnh trên thiết bị 3–4 GB RAM.

### 12.3. Giới hạn môi trường build

- `assembleRelease` chưa hoàn tất vì Gradle gặp lỗi certificate `PKIX` khi phân giải dependency release.
- Offline cache cũng thiếu một số artifact release.
- Lint/UTP gặp cùng giới hạn tải dependency.
- Debug minified đã build và chạy; release artifact vẫn cần xác nhận ở môi trường Maven/certificate ổn định.

## 13. Rủi ro và việc còn lại theo ưu tiên

### P1 — cần xử lý trước khi coi là hoàn tất

1. Chuyển CCCD sang đúng QR-only: sau parse hiển thị kết quả và cho lưu ngay; NFC là tùy chọn hoặc loại bỏ.
2. Thêm pending sync/retry cho thông tin CCCD hoặc báo lỗi thật khi Firestore không ghi được.
3. Sửa các `.first()` nhận nhầm `Loading` trong Plan Trip và Review submit.
4. Quyết định rõ Saved Places là metadata offline hay full offline; nếu full offline cần tải ảnh về bộ nhớ nội bộ.
5. Bổ sung test end-to-end Offline Sync cho Trip/Expense/Review.

### P2 — nên xử lý sau P1

1. Hỗ trợ update/delete review offline và hợp nhất review pending vào UI.
2. Khắc phục race của unique work `KEEP` hoặc enqueue một lượt tiếp theo khi worker kết thúc mà vẫn còn pending.
3. Xử lý EXIF orientation và bỏ `System.gc()` thủ công.
4. Đóng Camera executor/ML Kit scanner theo lifecycle.
5. Kiểm thử native dependency trên thiết bị page size 16 KB; emulator từng báo `PageSizeMismatchDialog`.
6. Kiểm thử multi-account đối với `getTripById`, vì truy vấn detail hiện không scope theo user.

### P3 — vận hành và vệ sinh repository

1. Hạn chế domain/quota hoặc thay khóa Geoapify/Unsplash/Pixabay đang hard-code trong APK.
2. Tăng `versionCode` trước khi phân phối bản cập nhật chính thức.
3. Sửa trailing whitespace trong một số file.
4. Xử lý thư mục `Travel_Mate/`: đây là repository Git lồng độc lập, đang untracked và không thuộc source app hiện tại.

## 14. Trạng thái Git và bàn giao

- Nhánh app: `fix-offline-sync`.
- HEAD: `7b9910e`.
- Remote branch: `origin/fix-offline-sync` cùng commit.
- Toàn bộ source app đã commit; không có thay đổi app chưa commit tại thời điểm bắt đầu báo cáo.
- Ngoại lệ: `Travel_Mate/` là thư mục untracked độc lập.
- Báo cáo này được tạo sau commit và sẽ xuất hiện như file mới chưa commit.

## 15. Kết luận cuối

Phần ổn định startup và migration Room đã hoàn thành tốt, có test và có bằng chứng chạy trên database lỗi thật. Offline Sync cho Trip và Expense đã đạt mức dùng được; Review đạt mức create/retry cơ bản. Saved Places mới là metadata offline. CCCD QR parser đã có nhưng luồng sản phẩm hiện vẫn bắt buộc NFC, không đúng yêu cầu QR-only và chưa thể coi là hoàn tất.

Ứng dụng có thể tiếp tục test chức năng trên emulator. Trước khi phát hành hoặc tuyên bố hoàn thiện Offline Sync/CCCD, nên xử lý nhóm P1 và chạy test trên thiết bị Android thật.
