# Backend FUTA

## Chạy backend bằng Docker Compose

Chạy từ thư mục gốc repo với Docker và Docker Compose. Tạo `.env.backend.local` từ mẫu rồi điền `AUTH_JWT_SECRET` bằng khóa ngẫu nhiên có ít nhất 32 byte UTF-8. Tệp local đã được Git bỏ qua. Compose chuyển cùng khóa, issuer và audience đến cả bốn thành phần.

```bash
cp .env.backend.example .env.backend.local  # Chỉ tạo ở lần đầu
# Điền AUTH_JWT_SECRET trước khi khởi động
docker compose --env-file .env.backend.local -f compose.backend.yml up -d --build --wait --remove-orphans
docker compose --env-file .env.backend.local -f compose.backend.yml ps
```

Gateway nhận request tại `http://localhost:8080`. Stack dùng một máy chủ MySQL 8.4 và ba database riêng: `FutaBus_AuthDb`, `futabus_transport_service` và `booking_db`. Tác vụ `mysql-init` tạo database còn thiếu, cấp quyền cho `MYSQL_USER` rồi thoát. Auth chạy EF Core migrations. Transport và Booking chạy Flyway.

Khi nâng cấp stack cũ, lệnh trên dùng lại volume MySQL và giữ dữ liệu Booking. `--remove-orphans` dọn container PostgreSQL cũ. Volume PostgreSQL được giữ lại. Dữ liệu Auth và Transport từ PostgreSQL cần được xuất và nhập riêng nếu muốn sử dụng lại. Với volume MySQL đã có, dùng mật khẩu root và mật khẩu `MYSQL_USER` khớp với tài khoản đã lưu trong volume.

```bash
curl http://localhost:8080/trips
curl http://localhost:8080/bookings/catalog/stations
```

Đăng nhập tại `POST /auth/login` bằng tài khoản mẫu `member1` / `Member@123`. `BOOKING_SEED_USER_ID=6` là ID của `member1` trong database Auth được khởi tạo mới. Nếu dùng dữ liệu Auth khác, điền ID thực tế của tài khoản mẫu hoặc đặt `BOOKING_SEED_ENABLED=false`.

Khi cập nhật bộ seed liên service, chạy từ gốc repo để nạp tài khoản và lịch chuyến trước, rồi nạp đơn và vé mẫu. Các lệnh dùng lại volume hiện có.

```bash
docker compose --env-file .env.backend.local -f compose.backend.yml up -d --build --no-deps --wait auth-service transport-service
docker compose --env-file .env.backend.local -f compose.backend.yml up -d --build --no-deps --wait booking-service
```

Khi chạy frontend trên máy, dùng `VITE_API_BASE_URL=http://localhost:8080`. Nếu cổng 8080 bận, đổi `GATEWAY_PORT` trong `.env.backend.local` và cập nhật `VITE_API_BASE_URL` theo cổng mới. Để kiểm thử thanh toán hoặc email, điền các biến `PAYOS_*` và `SMTP_*` trong `.env.backend.local`. PayOS có thể gọi đường dẫn `/bookings/payments/payos/webhook` qua Gateway khi đã thiết lập HTTPS công khai.

Để bật Google Sign-In, đặt `GOOGLE_CLIENT_ID` trong tệp môi trường Compose bằng `VITE_GOOGLE_CLIENT_ID` của frontend. Khi chạy Auth trực tiếp, dùng `Google__ClientId` hoặc `Google:ClientId` trong cấu hình .NET. Auth kiểm tra `aud` từ Google tokeninfo khớp chính xác Client ID này. [Hướng dẫn xác minh ID token của Google](https://developers.google.com/identity/gsi/web/guides/verify-google-id-token)

```bash
docker compose --env-file .env.backend.local -f compose.backend.yml logs -f
docker compose --env-file .env.backend.local -f compose.backend.yml down
```

`down` giữ dữ liệu database để lần chạy sau sử dụng lại.

## Chỉ chạy MySQL bằng Docker

Dùng cấu hình này khi chạy backend trực tiếp trên máy, chẳng hạn bằng `start-all.bat` trên Windows.

```bash
docker compose --env-file .env.backend.local -f docker-compose.yml up -d
docker compose --env-file .env.backend.local -f docker-compose.yml logs mysql-init
```

Khi `mysql-init` báo sẵn sàng, cấu hình Auth, Transport và Booking kết nối `127.0.0.1:3307` bằng `MYSQL_USER` và `MYSQL_PASSWORD`. Chế độ này lưu dữ liệu vào volume `futa_mysql_data`.

## Build backend với Maven

`pom.xml` là Maven Parent (`com.futabus:futabus-backend:0.0.1-SNAPSHOT`)
cho ba ứng dụng Java `gateway`, `transport-service`, `booking-service` và thư viện `futa-security-jwt` dùng chung.

Parent quản lý Java 21, Spring Boot 4.1.1, Spring Cloud 2025.1.3,
Lombok 1.18.46, MapStruct 1.6.3, annotation processors và cấu hình đóng gói
Spring Boot. Dependency riêng của từng service được khai báo trong POM của module.

`auth-service` dùng .NET và được build riêng.

Yêu cầu JDK 21 trở lên và Maven 3.6.3 trở lên. Chạy các lệnh sau từ thư mục `backend`:

```powershell
mvn clean verify
```

Build một module và các module phụ thuộc:

```powershell
mvn -pl transport-service -am clean verify
```

Khi chạy trực tiếp, đặt `AUTH_JWT_SECRET` trong môi trường của cả bốn tiến trình. Nếu tùy chỉnh `AUTH_JWT_ISSUER` hoặc `AUTH_JWT_AUDIENCE`, dùng cùng giá trị ở cả bốn. Mặc định issuer là `FutaBusAuthApi` và audience là `FutaBusClient`. Auth cũng đọc `JwtSettings` từ cấu hình .NET khi biến `AUTH_JWT_*` tương ứng vắng mặt. Gateway đọc các biến dùng chung.

Cài thư viện vào Maven local một lần trước khi chạy từng ứng dụng. `start-all.bat` thực hiện bước này tự động.

```powershell
mvn -pl futa-security-jwt -am install -DskipTests
```

Chạy từng ứng dụng trong terminal riêng.

```powershell
mvn -pl gateway spring-boot:run
mvn -pl transport-service spring-boot:run "-Dspring-boot.run.profiles=local"
mvn -pl booking-service spring-boot:run "-Dspring-boot.run.profiles=local"
```

Transport Service dùng MySQL, database `futabus_transport_service` và Flyway.
Xem cách kết nối trong [README của Transport](transport-service/README.md). Các bài kiểm thử API dùng H2 với profile `test`.
Booking Service cần cấu hình MySQL trong `application-local.yml` để chạy với
profile `local`.

### Kiểm thử đồng thời của Booking trên MySQL

`TicketApiTests` mặc định dùng H2. Để kiểm tra hành vi khóa của MySQL, đặt `FUTA_BOOKING_TEST_DB_URL`, `FUTA_BOOKING_TEST_DB_USER` và `FUTA_BOOKING_TEST_DB_PASSWORD` trỏ tới một schema MySQL thử nghiệm riêng. Flyway tạo schema và bộ test ghi đơn, ghế và vé thử. Chạy từ thư mục `backend`.

```shell
mvn -pl booking-service -am -Dtest=TicketApiTests -Dsurefire.failIfNoSpecifiedTests=false test
```

## Kiểm tra JWT qua HTTP

Chạy [kịch bản JWT](scripts/test-jwt-security.py) trên stack thử riêng có seed Auth, Transport và Booking. Dùng ID của `member1` trong `BOOKING_SEED_USER_ID` để tạo vé mẫu. Đặt mật khẩu tài khoản thử trong `FUTA_TEST_ADMIN_PASSWORD`, `FUTA_TEST_MEMBER1_PASSWORD`, `FUTA_TEST_MEMBER2_PASSWORD`, `FUTA_TEST_DRIVER_PASSWORD` và đặt khóa nội bộ trong `BOOKING_INTERNAL_KEY`. Kịch bản đăng nhập, gia hạn, đăng xuất và soát rồi hoàn tác một vé mẫu.

```bash
python3 backend/scripts/test-jwt-security.py --gateway http://127.0.0.1:8080 \
  --auth http://127.0.0.1:5001 --transport http://127.0.0.1:8081 --booking http://127.0.0.1:8082
```

Kịch bản cần cổng trực tiếp của Auth, Booking và Transport. Compose backend mặc định chỉ publish Gateway.

## Kiểm tra API bằng Postman hoặc Newman

Chạy toàn bộ collection theo thứ tự trên stack thử nghiệm. Khai báo các biến trong bảng ở environment cục bộ. Lệnh Newman chạy từ thư mục gốc repository. [Collection Gateway và Transport](postman/FUTA-Gateway-Trip-Service.postman_collection.json)

| Biến | Giá trị mặc định hoặc cách cấu hình |
| --- | --- |
| `gatewayBaseUrl` | `http://localhost:8080`. Gọi `/auth/login`, `/routes` và `/bookings/payments/payos/webhook` từ địa chỉ này. |
| `tripBaseUrl` | `http://localhost:8081/api/transport-service`. Phần gọi trực tiếp cần cổng Transport mở trên máy chạy Newman. |
| `adminUsername` | `admin`. |
| `adminPassword` | Điền mật khẩu Admin của stack thử nghiệm. Lưu environment bên ngoài repository. |

```bash
newman run backend/postman/FUTA-Gateway-Trip-Service.postman_collection.json \
  --environment /path/to/futa-local.postman_environment.json
```

Collection đăng nhập Admin trước khi ghi dữ liệu Transport. Mỗi lần chạy tạo một Member dành riêng cho các bước Auth và User. Các bước CRUD lấy ID từ phản hồi tạo tài nguyên rồi xóa điểm dừng, tuyến và trạm theo thứ tự. Ca quên mật khẩu dùng email chưa đăng ký, ca đặt lại mật khẩu và Google kiểm tra kết quả từ chối, còn ca PayOS kiểm tra định tuyến webhook bằng payload thử.

Để chạy [mẫu tài xế](test-driver.http) bằng REST Client trong VS Code, dùng stack local mới có seed Transport và Booking, đồng thời đặt `FUTA_TEST_DRIVER_PASSWORD` trong môi trường của VS Code. Chạy lần lượt từ bước đăng nhập. Tệp lấy Bearer token từ phản hồi đăng nhập và mã vé từ danh sách hành khách.

## Kiểm tra thanh toán và hoàn vé local

1. Giữ ghế trên chuyến đang mở bán còn ít nhất 5 giờ trước giờ xuất bến. Mở phiên thanh toán để Booking tạo bản ghi giao dịch. Khi PayOS chưa có cấu hình và đơn chưa thử mở phiên PayOS, hộp thoại hiện nút giả lập.
2. Chọn **Thanh toán thành công (Giả lập)** trong cửa sổ thanh toán hoặc gọi `POST /bookings/{id}/simulate-pay` bằng Bearer token của chủ đơn. Vé mới có phương thức `SIMULATED`. Nếu đơn đã thử mở phiên PayOS, API mô phỏng trả 409 `PAYOS_CHECKOUT_STARTED`.
3. Gửi yêu cầu hủy vé từ màn chi tiết hoặc gọi `POST /tickets/{code}/cancel`. Dùng `GET /tickets/{code}/refund` để xem kết quả. Tác vụ xử lý định kỳ hoàn tiền mô phỏng, hủy vé và trả đúng ghế của vé đó trong cùng một giao dịch.

Booking từ chối mở phiên hoặc thanh toán mô phỏng cho chuyến đã hoàn tất với HTTP 409 `TRIP_COMPLETED`. Nếu PayOS xác nhận đã nhận tiền sau khi chuyến hoàn tất, Booking đưa đơn vào `PAYMENT_REVIEW` và giải phóng ghế đang giữ. Khách vẫn có thể thanh toán đơn còn hạn khi điều phối chỉ tạm dừng bán. Booking xác minh lại sơ đồ ghế khi mở phiên và trước khi phát vé. Khi sơ đồ không còn chứa một ghế đã giữ, mô phỏng trả HTTP 409 `SEAT_LAYOUT_CHANGED` và tiền PayOS đã xác nhận được đưa vào đối soát.

Mỗi payment mới nhận một mã PayOS từ số tự tăng của database. Bấm mở lại phiên dùng cùng mã, kể cả khi chưa cấu hình PayOS. Mã giao dịch mô phỏng gắn với ID đơn. Flyway V6 giữ mã đã lưu của các giao dịch trước đó. Nếu dữ liệu cũ có nhiều payment cùng mã PayOS, Booking bỏ qua xác nhận tự động cho mã đó để đối soát thủ công.

Yêu cầu hoàn vé của giao dịch PayOS chuyển sang `REVIEW_REQUIRED`. Vé vẫn hợp lệ theo trạng thái hành trình và ghế vẫn ở trạng thái đã bán. PayOS cung cấp thao tác hủy link và lệnh chi riêng. Đồ án dùng luồng mô phỏng cho bước hoàn tiền và ghi nhận yêu cầu đối soát cho giao dịch PayOS. [Tài liệu API PayOS](https://payos.vn/docs/api/)
