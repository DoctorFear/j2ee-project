# Hệ thống quản lý vận tải hành khách FUTA

Website đặt vé xe đường dài và quản lý vận tải hành khách liên tỉnh. Hệ thống hỗ trợ toàn bộ quy trình từ cấu hình tuyến và trạm dừng, lập lịch chuyến, phân công phương tiện và tài xế, đặt vé và thanh toán trực tuyến, phát hành vé điện tử, đón/trả khách đến thống kê doanh thu.

Tài liệu này giới thiệu kiến trúc, phân công công việc, tổ chức mã nguồn và quy trình chạy hệ thống để các thành viên phát triển thống nhất và phục vụ đánh giá đồ án.

## 1. Công nghệ và kiến trúc

| Thành phần        | Công nghệ                                                      | Trách nhiệm                                                                   | Cổng local                    |
| ----------------- | -------------------------------------------------------------- | ----------------------------------------------------------------------------- | ----------------------------- |
| Frontend          | React, TypeScript, Vite, React Router                          | Giao diện cho khách hàng, quản trị/điều phối và tài xế                        | 5173                          |
| API Gateway       | Spring Cloud Gateway                                           | Cổng API chung, định tuyến, CORS, chặn đường dẫn nội bộ                       | 8080                          |
| Auth Service      | .NET (ASP.NET Core Web API), Entity Framework Core, MySQL      | Tài khoản, vai trò, đăng nhập, đăng ký và token                               | 5001                          |
| Transport Service | Spring Boot, JPA, Flyway, MySQL                                | Tuyến, trạm, chuyến, xe, tài xế, giá vé và điều phối                          | 8081                          |
| Booking Service   | Spring Boot, Spring Security, JPA, Flyway                      | Đơn đặt, giữ ghế, thanh toán, vé điện tử và soát vé                           | 8082                          |
| Database          | MySQL 8.4                                                     | Ba database riêng cho Auth, Transport và Booking                            | 3306 (mặc định)              |

Các backend/frontend chạy trên môi trường local. Database có thể cài trực tiếp hoặc chạy trong container, tùy môi trường từng thành viên; cấu hình kết nối phải khớp database đang sử dụng. Hệ thống không sử dụng RabbitMQ. Giao tiếp giữa các service qua HTTP. Frontend gọi API qua Gateway. Gateway kiểm tra JWT và quyền theo API. Auth, Transport và Booking xác minh lại JWT và thực thi quyền trên dữ liệu ở từng service.

Các thư viện giao diện gồm Lucide React cho icon và qrcode.react cho mã QR. Font chữ sử dụng Plus Jakarta Sans. Booking tích hợp PayOS và gửi email xác nhận vé/thông báo hoãn chuyến; Trip tổng hợp báo cáo và xuất Excel bằng Apache POI.

Luồng kiến trúc:

```text
Frontend React :5173
        |
        v
Gateway :8080
        |-- /auth/**, /user/** (PrefixPath=/api) ------------> Auth :5001 ----> MySQL (FutaBus_AuthDb)
        |-- API tuyến, chuyến, điều phối (PrefixPath=/api/transport-service) -> Trip :8081 ----> MySQL (futabus_transport_service)
        |-- API ghế, đơn, vé, soát vé (PrefixPath=/api) -----> Booking :8082 -> MySQL (booking_db)

Trip <---- HTTP nội bộ ----> Booking
Trip ------ HTTP nội bộ ---> Auth
```

## 2. Phân công công việc

| Thành viên | Phần phụ trách                | Nội dung                                                                                                                                                   |
| ---------- | ----------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Mai Phương | Khách hàng và đặt vé          | Tìm chuyến theo chặng, lọc nâng cao, chọn ghế, giữ chỗ, thông tin đón/trả, thanh toán, danh sách vé, vé điện tử và yêu cầu hủy/hoàn theo chính sách        |
| Văn Thuật  | Quản trị và điều phối         | Quản lý tuyến/trạm, giá vé, lập lịch chuyến, gán xe/tài xế, doanh thu và tỷ lệ lấp đầy                                                                     |
| Vũ Sang    | Tài xế và soát vé             | Lịch chuyến được phân công, danh sách khách theo trạm, gọi khách, quét QR, cập nhật lên/xuống xe và nhật ký chuyến                                         |
| Sơn        | Xác thực và phân quyền (Auth) | Auth Service bằng .NET, phân quyền 3 vai trò (Member/Admin/Driver), Google OAuth 2.0, bảo mật JWT & Refresh Token, hồ sơ cá nhân và tích hợp Auth Frontend |

Việc chia theo người dùng không đồng nghĩa mỗi thành viên sở hữu riêng một service. Booking cung cấp dữ liệu vé/hành khách cho khách hàng, quản trị và tài xế; Trip cung cấp dữ liệu chuyến/lộ trình cho cả ba phân hệ. Các thay đổi hợp đồng dữ liệu và API cần được thống nhất giữa các phần sử dụng.

Công nghệ và kiến trúc tuân theo tài liệu `cau_truc_thu_muc_FUTA.docx`. Cả ba nhóm người dùng đăng nhập chung tại `/login`; chỉ khách hàng tự đăng ký tại `/register`. Đăng nhập Google OAuth 2.0 chính thức được tích hợp cho khách hàng (`Member`), liên kết tài khoản tự động và hỗ trợ quy trình tạo/đổi mật khẩu linh hoạt trên trang hồ sơ cá nhân.

## 3. Chức năng và phân quyền

### Xác thực và tài khoản

- Phân hệ gồm 3 vai trò: `Member` (Khách hàng), `Admin` (Quản trị viên) và `Driver` (Tài xế / Soát vé).
- Đăng ký khách hàng: Máy chủ tự gán vai trò `Member`, không nhận role từ biểu mẫu đăng ký, validate chuẩn định dạng SĐT (10 số VN) và kiểm tra email duy nhất (`IX_users_Email`).
- Đăng nhập hệ thống: Cấp Access Token JWT (15 phút) và Refresh Token (3 ngày). Tự động điều hướng theo quyền (`Admin` vào `/admin/routes`, `Driver` vào `/driver/trips`, `Member` về trang chủ `/`).
- Đăng nhập Google OAuth 2.0: Tích hợp `@react-oauth/google` và endpoint backend `POST /api/auth/google-login` xác minh token với Google API; tự động liên kết tài khoản qua email và sinh username tự động không trùng lặp (`GenerateUniqueUsernameAsync`).
- Chính sách bảo mật đăng nhập Google: Chỉ áp dụng cho vai trò `Member`. Tài khoản `Admin` và `Driver` bắt buộc phải đăng nhập bằng thông tin tài khoản nội bộ để đảm bảo an ninh vận hành.
- Cơ chế Silent Refresh Token tự động tại Frontend: Tự động gia hạn ngầm khi access token hết hạn mà không làm gián đoạn người dùng.
- Quên mật khẩu & Đặt lại mật khẩu: Gửi liên kết xác thực qua Email có thời hạn 15 phút.
- Hồ sơ cá nhân & Mật khẩu linh hoạt (`/profile`):
  - Dành riêng cho `Member` với layout và CSS cô lập (`CustomerHeader.css`).
  - Tự động nhận diện tài khoản Google chưa có mật khẩu (`hasPassword: false`) để hiển thị form **"Tạo mật khẩu"** (2 trường: mật khẩu mới và xác nhận).
  - Đối với tài khoản đã có mật khẩu (`hasPassword: true`), hiển thị form **"Đổi mật khẩu"** chuẩn (3 trường: mật khẩu hiện tại, mật khẩu mới và xác nhận).
- Khi khởi động với cơ sở dữ liệu Auth mới, seeder tạo 50 tài khoản thử nghiệm gồm 5 Admin (`Admin@123`), 5 Member (`Member@123`), 40 Driver (`Driver@123`).
- Chi tiết kỹ thuật xem tại: `backend/auth-service/readmeAuth.MD`.

### Khách hàng

- Tìm chuyến theo điểm đón, điểm trả, ngày đi và ngày về; đảo chiều hành trình.
- Lọc giờ đón, loại xe, vị trí/tầng ghế, khoảng giá; sắp xếp theo giá, giờ và ghế trống.
- Xem lộ trình các trạm, địa chỉ, mốc giờ và chính sách vé.
- Chọn ghế theo cấu hình xe, tối đa 5 ghế mỗi đơn; nhập thông tin liên hệ và điểm đón/trả.
- Giữ chỗ 10 phút, thanh toán PayOS, nhận vé điện tử và email xác nhận.
- Quản lý vé sắp khởi hành/lịch sử, xem chi tiết, xuất trình QR và đặt lại tuyến.
- Hủy và hoàn toàn bộ tiền vé qua PayOS khi còn ít nhất 5 tiếng trước giờ xe khởi hành tại bến đầu tuyến. Chỉ hủy vé và trả lại ghế sau khi PayOS xác nhận hoàn tiền thành công.
- Khứ hồi tìm theo hai chiều và đặt vé từng lượt. Đón/trả tại các trạm hợp lệ của Transport; trung chuyển được bổ sung khi có danh mục khu vực phục vụ.

### Quản trị và điều phối

- **Tổng quan vận hành (Dashboard):** Thống kê số lượng chuyến, phương tiện hoạt động, tài xế sẵn sàng, doanh thu ròng sau hoàn; biểu đồ tài chính theo ngày khởi hành, biểu đồ trạng thái chuyến và danh sách khởi hành sắp tới.
- **Mạng lưới vận tải (Trạm, Tuyến, Lộ trình):**
  - Quản lý bến xe/văn phòng/trạm dừng và lịch sử địa chỉ theo mốc thời gian.
  - Quản lý tuyến đường và phiên bản khai thác: mã tuyến, số phiên bản, giá cơ bản, hiệu lực thời gian riêng biệt không chồng chéo.
  - Quản lý lộ trình & điểm dừng: thứ tự dừng liên tục bắt đầu từ 1, khoảng cách km, thời gian tích lũy từ điểm đầu, cờ cho phép đón/trả khách. Ràng buộc an toàn: điểm đầu tiên bắt buộc có cự ly = 0 và offset = 0.
- **Nguồn lực (Phương tiện & Tài xế):**
  - Quản lý đội xe: biển số xe, loại xe (Ghế ngồi, Giường nằm, Limousine), sức chứa, đổi nhanh trạng thái khai thác (Hoạt động, Bảo trì, Ngừng hoạt động). Chặn xóa xe đang gắn với chuyến đi.
  - Quản lý tài xế: họ tên, số điện thoại, số GPLX, hạng bằng lái, ngày hết hạn GPLX và trạng thái hoạt động. Chặn xóa tài xế đang được phân công ca trực.
- **Điều hành chuyến xe (Trips & Phân công):**
  - Lập lịch chuyến mới ở trạng thái bản nháp (`DRAFT`), chọn tuyến, phương tiện và giá vé; kiểm tra xung đột thời gian và tính hợp lệ của lộ trình.
  - Phân công tài xế: tài xế chính (`PRIMARY`) và tài xế phụ/thay ca (`RELIEF`). Kiểm tra đủ điều kiện: tài xế hoạt động và không trùng lịch ca trực.
  - Vòng đời chuyến xe: Phát hành chuyến (`DRAFT` → `SCHEDULED`), điều chỉnh trạng thái bán vé (`NOT_OPEN`, `OPEN`, `PAUSED`, `CLOSED`), cập nhật giờ khởi hành/đến ước tính, và hủy chuyến kèm lý do xác thực.
  - Phân quyền & an toàn dữ liệu: Chỉ cho phép chỉnh sửa thông tin bản nháp hoặc xóa chuyến khi đang ở trạng thái `DRAFT`. Chuyến đã công bố hoặc vận hành được quản lý qua các hành động nghiệp vụ chuyên biệt.
- **Đối soát & Thống kê doanh thu:**
  - Theo dõi vé hợp lệ, tiền thu, tiền hoàn và phiên bản đối soát nguồn theo từng chuyến. Hỗ trợ ingest dữ liệu thống kê theo phiên bản tăng dần.

### Tài xế

- Xem lịch chuyến được phân công, phương tiện, lộ trình, tiến độ đón khách và thông báo điều hành.
- Xem danh sách hành khách gom theo trạm đón/trả, tìm theo tên/ghế/điện thoại/mã vé và gọi nhanh.
- Soát QR hoặc nhập vé tay; xác nhận lên/xuống xe và xem nhật ký chuyến.
- Chỉ tài xế được phân công mới được thao tác; từ chối vé sai chuyến hoặc đã soát.

### Route giao diện

| Route                                                 | Vai trò            | Nội dung                                                  |
| ----------------------------------------------------- | ------------------ | --------------------------------------------------------- |
| `/login`, `/register`                                 | Công khai          | Đăng nhập chung (Form + Google OAuth), đăng ký khách hàng |
| `/forgot-password`, `/reset-password`                 | Công khai          | Quên và đặt lại mật khẩu qua email xác thực               |
| `/`                                                   | Công khai / Member | Tìm chuyến; đặt vé yêu cầu đăng nhập                      |
| `/trips/:code/book`                                   | Member             | Chọn ghế và thanh toán                                    |
| `/my-tickets`, `/profile`                             | Member             | Quản lý vé và hồ sơ cá nhân khách hàng                    |
| `/admin`                                              | Admin              | Tổng quan vận hành và biểu đồ thống kê điều hành          |
| `/admin/account`                                      | Admin              | Xem thông tin tài khoản quản trị viên                     |
| `/admin/stations`                                     | Admin              | Quản lý danh sách trạm dừng, bến xe                       |
| `/admin/routes`                                       | Admin              | Quản lý mạng lưới tuyến và phiên bản khai thác            |
| `/admin/route-stops`                                  | Admin              | Thiết lập điểm đón/trả và thứ tự lộ trình trên tuyến      |
| `/admin/vehicles`                                     | Admin              | Quản lý đội xe, loại dịch vụ và trạng thái bảo trì        |
| `/admin/drivers`                                      | Admin              | Quản lý danh sách nhân sự tài xế và GPLX                  |
| `/admin/trips`                                        | Admin              | Lập lịch chuyến, điều phối vòng đời và mở bán             |
| `/admin/trip-drivers`                                 | Admin              | Phân công tài xế chính và tài xế thay ca theo chuyến      |
| `/admin/trip-statistics`, `/admin/reports`            | Admin              | Báo cáo thống kê, đối soát số vé và doanh thu chuyến     |
| `/driver/trips`                                       | Driver             | Lịch các chuyến xe được phân công                         |
| `/driver/trips/:code/passengers`                      | Driver             | Danh sách hành khách theo điểm đón/trả                    |
| `/driver/trips/:code/scan`, `/driver/trips/:code/log` | Driver             | Quét mã QR soát vé và nhật ký chuyến đi                   |

> **Cơ chế điều hướng bảo vệ (`ProtectedRoute`)**: Không sử dụng trang 403 trung gian gây gián đoạn trải nghiệm người dùng. Khi truy cập vào route không thuộc quyền hạn, hệ thống tự động nhận diện vai trò và điều hướng thẳng về khu vực tương ứng của người dùng (`/admin/routes` cho Admin, `/driver/trips` cho Driver, hoặc `/` cho Member). Nếu chưa đăng nhập, tự động chuyển về `/login` kèm lưu lại trang đang truy cập để quay lại sau khi đăng nhập thành công.

## 4. Cấu trúc thư mục

```text
j2ee-project/
├── README.md
├── frontend/
│   └── src/
│       ├── app/                Khởi tạo, layout, guard, route và provider
│       ├── api/                HTTP client và xử lý phiên dùng chung
│       ├── features/
│       │   ├── auth/           Đăng nhập, đăng ký và trạng thái phiên
│       │   ├── customer/       Tìm chuyến, đặt chỗ và vé khách hàng
│       │   ├── admin/          Quản trị và điều phối
│       │   ├── account/        Hồ sơ cá nhân
│       │   └── driver/         Trang tài xế
│       ├── components/         Thành phần dùng chung
│       ├── lib/                Tiện ích, định dạng và biến môi trường
│       └── styles/             CSS toàn cục và CSS quản trị
└── backend/
    ├── pom.xml                 Maven parent cho các service Spring Boot
    ├── auth-service/           .NET Auth Service và EF migrations
    ├── transport-service/      Tuyến, trạm, chuyến, xe và tài xế
    ├── booking-service/        Giữ ghế, đặt vé, thanh toán và vé điện tử
    ├── gateway/                Gateway, CORS và định tuyến API
    ├── infra/                  Tài nguyên hạ tầng dùng chung
    └── postman/                Bộ sưu tập kiểm tra API
```

Đây là cấu trúc tổ chức của hệ thống; các thành viên đặt mã nguồn vào đúng module và tầng tương ứng khi bổ sung chức năng. Không gộp controller, logic nghiệp vụ và truy cập dữ liệu vào một file.

### Kiểu dữ liệu frontend

| Tệp dùng chung trong `frontend/src/features/customer/types/` | Nội dung      | Phân hệ sử dụng                     |
| ------------------------------------------------------------ | ------------- | ----------------------------------- |
| `station.ts`                                                 | `Station`     | Khách hàng, quản trị, tài xế        |
| `route-stop.ts`                                              | `Station`     | Tuyến, chuyến và lộ trình           |
| `seat.ts`                                                    | `Seat`        | Đặt chỗ, sơ đồ hành khách, soát vé  |
| `vehicle.ts`                                                 | `VehicleType` | Phương tiện và chuyến               |
| `pricing.ts`                                                 | `Pricing`     | Quản trị giá và bán vé              |
| `trip.ts`                                                    | `Trip`        | Cả ba phân hệ                       |
| `contact.ts`                                                 | `Contact`     | Thông tin người đặt/hành khách      |
| `ticket.ts`                                                  | `Ticket`      | Vé, danh sách hành khách và soát vé |

Kiểu riêng cho khách hàng nằm tại `frontend/src/features/customer/types/`: `search.ts` chứa `SearchCriteria`, `booking.ts` chứa `BookingDraft`. Import trực tiếp từ tệp nghiệp vụ, không tạo một tệp `customer.ts` để tập hợp tất cả kiểu. Khi thêm DTO hoặc thực thể dùng chung, đặt tệp tương ứng trong `src/types/`; kiểu chỉ phục vụ một feature đặt trong `features/<feature>/types/`.

## 5. Database và quy tắc dữ liệu

| Database                    | Service sở hữu | Hệ quản trị CSDL | Nhóm dữ liệu                                                                              |
| --------------------------- | -------------- | ---------------- | ----------------------------------------------------------------------------------------- |
| `FutaBus_AuthDb`            | Auth           | MySQL            | Tài khoản `users`, vai trò và refresh token                                               |
| `futabus_transport_service` | Trip           | MySQL            | Trạm, địa chỉ, đoạn đường, tuyến, điểm dừng, xe, tài xế, chuyến, phân công và thống kê vé |
| `booking_db`                | Booking        | MySQL            | Đơn đặt, giữ ghế, thanh toán và vé                                                        |

Auth, Transport và Booking dùng cùng MySQL trong môi trường local. Mỗi service sở hữu database và migration riêng. Các service trao đổi dữ liệu qua HTTP API.

Tổng số bảng được thiết kế theo phạm vi khoảng 15–20 bảng của đồ án; số lượng cụ thể phải thống nhất với mô hình dữ liệu và migrations. Không tạo FK chéo database. Các service liên kết bằng mã/ID như `user_id`, `trip_code`, `station_id`.

- `distanceKm` và `offsetMinutes` của trạm là giá trị tích lũy từ đầu tuyến; điểm đón phải đứng trước điểm trả.
- Giờ đón/trả tính bằng giờ xuất bến cộng offset; lưu ngày giờ đầy đủ, có múi giờ, để xử lý hành trình qua ngày.
- Giá do Trip tính; Booking xác minh và lưu giá tại lúc đặt, không tin giá gửi từ giao diện.
- Giữ ghế và phát hành vé phải chống trùng; theo cấu trúc đã chốt, ghế khóa theo `trip_code + seat_code` cho toàn chuyến.
- PayOS callback xử lý idempotent, kiểm tra chữ ký, số tiền và mã đơn; chỉ phát hành vé sau khi xác nhận thanh toán thành công.
- Trạng thái thanh toán/vé tách khỏi trạng thái lên/xuống xe.
- Occupancy = tổng vé thực bán / tổng sức chứa × 100%; từ 80% là Cao, từ 50% đến dưới 80% là Trung bình, dưới 50% là Thấp.
- Auth dùng EF migrations. Trip hiện dùng `ddl-auto=update` khi phát triển Station; trước khi triển khai production cần chuyển sang migration có phiên bản.

Booking đọc `ticketPrice` của Transport và áp dụng nguyên giá toàn tuyến cho các chặng đón/trả hợp lệ. Cấu hình mã ghế theo từng `vehicleId` nằm trong `booking.vehicle-seats`; số ghế phải khớp sức chứa xe và `capacitySnapshot`. Chỉ chuyến `SCHEDULED` và `OPEN`, tuyến/xe đang hoạt động và sơ đồ hợp lệ mới được mở bán.

## 6. Chuẩn bị môi trường

- Git, Node.js và npm để phát triển frontend. Frontend đã được kiểm tra với Node.js 24 và npm 11.
- .NET SDK 10 và công cụ Entity Framework Core 10 tương thích cho Auth.
- JDK 21, cấu hình `JAVA_HOME` đúng JDK. Mỗi service Java có Maven Wrapper; không bắt buộc cài Maven riêng.
- MySQL 8.4 cho Auth, Transport và Booking. Có thể cài trực tiếp hoặc chạy bằng Docker Compose.
- Thông tin merchant PayOS, IPN công khai và SMTP để chạy thanh toán/gửi email.
- Microsoft Edge nếu sử dụng script kiểm tra giao diện Playwright trong repository.

Kiểm tra các công cụ sử dụng trên máy; Maven và CLI database không bắt buộc nếu dùng Wrapper hoặc công cụ quản lý tương ứng:

```powershell
node --version
npm --version
dotnet --version
java -version
mvn -version
mysql --version
```

### Điều kiện chạy backend

Các database phải sẵn sàng và thông tin kết nối trong cấu hình local phải đúng môi trường từng thành viên. Auth cần áp dụng EF migrations trước lần chạy trên database mới. Transport và Booking hiện mặc định chọn profile `local` khi không chỉ định profile khác. Thanh toán cần thông tin merchant PayOS và IPN công khai; email cần cấu hình SMTP hợp lệ.

## 7. Cấu hình local

| Thành phần | Tệp cấu hình                                                         | Giá trị cần khai báo                                                                                                   |
| ---------- | -------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------- |
| Frontend   | `frontend/.env.development`                                          | `VITE_API_BASE_URL=http://localhost:8080`                                                                              |
| Auth       | `backend/auth-service/src/AuthService.Api/appsettings.json`          | Kết nối MySQL `FutaBus_AuthDb`, JWT secret, SMTP và URL frontend. Dùng mẫu `appsettings.example.json`.               |
| Trip       | `backend/transport-service/src/main/resources/application-local.yml` | Cổng API 8081, kết nối MySQL `futabus_transport_service` theo máy. Dùng mẫu `application.example.yaml`.                 |
| Booking    | `backend/booking-service/src/main/resources/application-local.yml`   | MySQL `booking_db`, JWT secret/issuer/audience khớp Auth, URL Transport, sơ đồ ghế từng xe, khóa nội bộ, PayOS và SMTP |
| Gateway    | `backend/gateway/src/main/resources/application.yaml`                | Cổng 8080, định tuyến service và CORS cho frontend cổng 5173                                                           |

Tên các trường cấu hình backend phải khớp với lớp cấu hình của service. Không commit mật khẩu, token, secret PayOS, khóa RSA riêng hoặc tệp cấu hình local. Các tệp example chỉ chứa tên trường và giá trị không nhạy cảm.

Tạo cấu hình frontend từ thư mục gốc:

```powershell
if (!(Test-Path frontend/.env.development)) { Copy-Item frontend/.env.example frontend/.env.development }
```

Khi chạy MySQL trực tiếp trên máy, tạo ba database:

```sql
CREATE DATABASE IF NOT EXISTS FutaBus_AuthDb CHARACTER SET utf8mb4;
CREATE DATABASE IF NOT EXISTS futabus_transport_service CHARACTER SET utf8mb4;
CREATE DATABASE IF NOT EXISTS booking_db CHARACTER SET utf8mb4;
```

Cấp quyền trên từng database cho tài khoản kết nối tương ứng. Auth áp dụng migration qua `dotnet ef database update`. Transport và Booking chạy Flyway khi khởi động. Nếu dùng Docker Compose, tác vụ `mysql-init` tạo các database và cấp quyền trước khi các service chạy migration.

Auth ký JWT bằng HS256. Đặt chung `AUTH_JWT_SECRET` có ít nhất 32 byte UTF-8 cho Auth, Gateway, Booking và Transport. Issuer mặc định là `FutaBusAuthApi` và audience mặc định là `FutaBusClient`. Khi tùy chỉnh, đặt chung `AUTH_JWT_ISSUER` và `AUTH_JWT_AUDIENCE`. Giữ khóa trong cấu hình backend local hoặc biến môi trường.

## 8. Chạy toàn hệ thống

Có thể chạy Gateway, Auth, Transport, Booking và database bằng [Docker Compose](backend/README.md#chạy-backend-bằng-docker-compose). Frontend chạy riêng trên máy.

Khi chạy từng service trên máy, khởi động **MySQL → Auth → Transport → Booking → Gateway → Frontend**. Chạy các service ở terminal riêng. Các đường dẫn trong các lệnh này tính từ thư mục gốc repository. Cài thư viện JWT vào Maven local trước khi mở từng ứng dụng Java.

```powershell
mvn -f backend/pom.xml -pl futa-security-jwt -am install -DskipTests
```

### Auth Service (.NET - Cổng 5001)

Có 2 cách chạy:

- **Cách 1 (Bằng Visual Studio - Khuyên dùng)**: Mở tệp `backend/auth-service/AuthService.sln` bằng Visual Studio và nhấn nút **Play (http)** hoặc `Ctrl + F5`. Trình duyệt sẽ tự động mở Swagger UI tại `http://localhost:5001/swagger`.
- **Cách 2 (Bằng Terminal)**:

```powershell
dotnet ef database update --project backend/auth-service/src/AuthService.Api
dotnet run --project backend/auth-service/src/AuthService.Api --urls "http://localhost:5001"
```

_(Chi tiết cấu trúc, danh sách DTOs, endpoint Google Auth, câu lệnh CLI và 50 tài khoản seed sẵn cho 3 vai trò xem trong [tài liệu Auth](backend/auth-service/readmeAuth.MD))._

### Transport Service

Transport dùng các biến JWT dùng chung ở mục 7. Đặt `BOOKING_INTERNAL_KEY` trùng với `booking.internal-key` của Booking. Transport mặc định gọi Booking tại `http://localhost:8082`. Có thể đổi địa chỉ bằng `BOOKING_SERVICE_URL`. Docker Compose truyền các biến này từ tệp cấu hình backend.

```powershell
mvn -f backend/transport-service/pom.xml spring-boot:run "-Dspring-boot.run.profiles=local"
```

Transport kết nối MySQL `futabus_transport_service` và quản lý schema bằng Flyway. Xem [cấu hình của Transport](backend/transport-service/README.md).

### Booking Service

Tạo cấu hình từ mẫu nếu chưa có, thực hiện từ thư mục gốc repository:

```powershell
if (!(Test-Path backend/booking-service/src/main/resources/application-local.yml)) { Copy-Item backend/booking-service/src/main/resources/application-local.example.yml backend/booking-service/src/main/resources/application-local.yml }
```

Điền cấu hình local trước khi chạy:

- `spring.datasource`: tài khoản MySQL có quyền trên `booking_db`; Flyway tự tạo bảng khi khởi động, không cần chạy thủ công SQL bảng.
- `booking.jwt-secret` lấy từ `AUTH_JWT_SECRET` trong cấu hình mẫu.
- `booking.transport-url` mặc định là `http://localhost:8081/api/transport-service`. `booking.transport-zone` mặc định là `Asia/Ho_Chi_Minh` để Booking đọc đúng giờ chuyến do Transport trả về.
- `booking.vehicle-seats`: khóa là ID xe thực tế, giá trị là danh sách mã ghế theo đúng thứ tự trên xe, ví dụ `"1": [A01, A02, B01, B02]` cho xe 4 chỗ. Với xe 34 chỗ, khai báo đủ các mã ghế thực tế. Để trống hoặc lệch sức chứa thì chuyến không mở bán.
- `booking.PayOS`: tài khoản merchant, access key, secret key và IPN URL công khai `https://<host>/api/bookings/payments/PayOS/ipn`. Endpoint mặc định là PayOS sandbox; cấu hình endpoint tương ứng tài khoản sử dụng.
- `spring.mail` và `booking.email-from`: tài khoản SMTP gửi vé; Gmail dùng mật khẩu ứng dụng. Email có mã vé, thông tin đón và ảnh QR đính kèm; gửi lỗi sẽ được thử lại.
- `booking.internal-key`: khóa riêng dùng giữa các backend; không đưa khóa này vào biến `VITE_*`.

Chạy Booking từ thư mục gốc repository:

```powershell
mvn -f backend/booking-service/pom.xml spring-boot:run "-Dspring-boot.run.profiles=local"
```

Có thể dùng Maven Wrapper trong từng service nếu không cài Maven riêng. Booking chạy tại `http://localhost:8082`. Frontend dùng `VITE_API_BASE_URL=http://localhost:8080` để gọi qua Gateway. Tiền và trạng thái thành công lấy từ backend; frontend không tự xác nhận thanh toán. Giao dịch về sau khi hết hạn/nhả ghế chuyển sang `PAYMENT_REVIEW` để đối soát và không phát vé trùng ghế.

| API Booking qua Gateway                                                                                           | Quyền và chức năng                                              |
| ----------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------- |
| `GET /api/bookings/catalog/stations`, `GET /api/bookings/catalog/trips`, `GET /api/bookings/catalog/trips/{code}` | Công khai, danh mục trạm/chuyến từ Transport                    |
| `POST /api/bookings/hold`                                                                                         | Member, giữ tối đa 5 ghế, tối đa 600 giây và không vượt giờ đón |
| `GET /api/bookings/{id}`, `DELETE /api/bookings/{id}/hold`                                                        | Chủ đơn tra cứu/nhả ghế chưa thanh toán                         |
| `POST /api/bookings/{id}/pay`                                                                                     | Chủ đơn tạo hoặc lấy lại phiên PayOS                            |
| `POST /api/bookings/payments/PayOS/ipn`                                                                           | PayOS callback, bắt buộc xác minh chữ ký và số tiền             |
| `GET /api/tickets/my`, `GET /api/tickets/{code}`, `GET /api/tickets/{code}/qr`                                    | Chủ vé xem danh sách, thông tin và mã QR                        |
| `POST /api/tickets/{code}/cancel`, `GET /api/tickets/{code}/refund`                                               | Chủ vé yêu cầu hủy/tra cứu kết quả hoàn tiền                    |

Các đơn và vé được kiểm tra chủ sở hữu bằng `sub` trong JWT; mã người dùng, giá và trạng thái thanh toán không lấy từ dữ liệu khách gửi.

### API Gateway (Cổng 8080)

Chạy qua Maven:

```powershell
mvn -f backend/gateway/pom.xml spring-boot:run "-Dspring-boot.run.profiles=local"
```

Gateway tích hợp:

- Bộ lọc `InternalPathBlockFilter` tự động chặn mọi truy cập từ bên ngoài vào `/internal/**` với mã `403 Forbidden`.
- Bộ lọc CORS deduplication `DedupeResponseHeader=Access-Control-Allow-Origin Access-Control-Allow-Credentials, RETAIN_FIRST` ngăn trùng lặp header CORS giữa Gateway và microservices.
- Định tuyến `/bookings/**`, `/tickets/**`, `/trips/{code}/seats` và `/driver/trips/{code}/**` (qua filter `PrefixPath=/api`) tới Booking Service; `/auth/**`, `/user/**` (qua filter `PrefixPath=/api`) tới Auth Service; các API vận tải (`/trips/**`, `/routes/**`, `/stations/**`, `/vehicles/**`, `/drivers/**`, `/driver/trips`, v.v.) qua filter `PrefixPath=/api/transport-service` tới Transport Service. Gateway đồng bộ chuẩn hóa bỏ pattern `/api` ở predicates và chuyển tiếp bằng bộ lọc `PrefixPath` tương ứng.
  _(Chi tiết cấu hình Gateway: `backend/gateway/src/main/resources/application.yaml`)._

### Frontend

```powershell
cd frontend
npm ci
npm run dev
```

Truy cập [http://localhost:5173](http://localhost:5173). API base URL lấy từ `.env.development`; khởi động lại Vite sau khi đổi biến môi trường. Trước khi kiểm tra luồng end-to-end, các feature phải được nối với API, Auth và dữ liệu database của service tương ứng.

Các trang khách hàng gọi `src/features/customer/api/bookingApi.ts` qua HTTP client dùng chung `src/api/client.ts`: tìm chuyến từ Transport thông qua Booking, giữ ghế, thanh toán và quản lý vé. Sơ đồ ghế và trạng thái vé lấy từ backend; tải lại trang thanh toán sẽ khôi phục phiên giữ chỗ còn hiệu lực.

### Dữ liệu khởi tạo local

- Auth sử dụng `Data/Seed/DatabaseSeeder.cs` hiện có để tạo tài khoản/vai trò.
- Transport sử dụng `backend/transport-service/src/main/java/com/futabus/transport/seed/DatabaseSeeder.java`: đồng bộ 20 chuyến (`SEED-01` đến `SEED-20`), tuyến/trạm, phương tiện và tài xế theo ngày Việt Nam; gồm giường nằm 34 chỗ, Limousine 22 chỗ và ghế ngồi 45 chỗ. Chuyến có các trạng thái mở bán, tạm dừng, đóng, nháp, đang chạy, hoàn thành, hủy.
- Booking sử dụng `backend/booking-service/src/main/java/com/futa/booking/seed/DatabaseSeeder.java`: chờ Transport sẵn sàng, bổ sung sơ đồ cho xe seed và tạo 5 booking / 13 vé cho tài khoản cấu hình tại `booking.seed.user-id`. Điền ID thực tế của tài khoản khách hàng trong Auth; có thể sử dụng tài khoản `member1` do Auth khởi tạo. Thông tin liên hệ có thể đặt tại `booking.seed.name`, `phone`, `email`.
- Transport dùng lại mã chuyến cố định `SEED-01` đến `SEED-20` và cập nhật ngày/giờ theo ngày Việt Nam mỗi lần khởi động; không tích lũy một bộ chuyến mới theo ngày. Booking xóa và tạo lại riêng các booking/vé/payment/refund seed có mã `SEED-...` khi khởi tạo; dữ liệu booking thật không thuộc các mã này.
- Lịch kiểm tra chính: TP. Hồ Chí Minh → Bình Định hôm nay có chuyến sau khoảng 2 và 7 tiếng tính từ lần seed đầu; ngày mai có 6 chuyến mở bán theo chiều đi và 2 chuyến chiều về. Các tuyến Nha Trang, Đà Lạt, Đà Nẵng nằm ở hai ngày tới. Ngày/giờ đã lưu không tự kéo dài khi khởi động lại.
- `member1` / `Member@123` có 8 vé sắp đi, 3 vé chuyến hoàn thành và 2 vé đã hủy/hoàn ngay sau lần seed đầu. Mỗi ghế là một vé, một booking có thể chứa nhiều vé.
- Vé seed không gửi email, không gọi PayOS và không tạo giao dịch thật; payment/refund của chúng chỉ là bản ghi giả trạng thái thành công. Dùng booking mới để kiểm tra thanh toán/hoàn tiền PayOS; không yêu cầu hoàn tiền cho vé seed.
- Seeder Java chỉ chạy ở profile `local`. Tắt bằng `futa.seed.enabled=false` ở Transport và `booking.seed.enabled=false` ở Booking. Khi tắt seeder Booking, cấu hình sơ đồ các xe cần mở bán trong `booking.vehicle-seats`.

## 9. Build và kiểm tra

### Frontend

Trong thư mục `frontend/`:

```powershell
npm run build
npm test
npm run preview
```

`build` kiểm tra TypeScript và tạo bundle trong `dist/`; `test` chạy Vitest; `preview` phục vụ bundle đã build để kiểm tra local, không thay thế cấu hình triển khai production.

Sau khi bật Vite, chạy từ thư mục gốc để kiểm tra thao tác, giới hạn ghế, vị trí popup và bố cục desktop/mobile:

```powershell
node frontend/scripts/check-ui.mjs
```

Script sử dụng Edge headless và đọc các trang tham chiếu theo đường dẫn khai báo trong script; chỉnh đường dẫn phù hợp máy nếu cần. Ảnh kiểm tra lưu trong `screenshots/` và không đưa vào Git.

### Backend

Sau khi các project backend đáp ứng điều kiện ở mục 6:

```powershell
dotnet build backend/auth-service/src/AuthService.Api
mvn -f backend/transport-service/pom.xml verify
mvn -f backend/booking-service/pom.xml verify
mvn -f backend/gateway/pom.xml verify
```

Bổ sung project test cho Auth và chạy `dotnet test` với đường dẫn solution/project test thực tế. Kiểm tra cả quyền truy cập và các tình huống nghiệp vụ: giữ trùng ghế, hết hạn giữ chỗ, callback trùng/lệch số tiền, delay chuyến có khách và soát vé sai chuyến.

## 10. Giao tiếp giữa các service

Mọi API nội bộ kèm `X-Internal-Key`; service nhận xác minh khóa, Gateway không định tuyến các đường dẫn này.

| Luồng          | Endpoint nội bộ                          | Mục đích                                               |
| -------------- | ---------------------------------------- | ------------------------------------------------------ |
| Trip → Auth    | `POST /internal/users`                   | Tạo tài khoản tài xế và liên kết `user_id`             |
| Booking → Trip | `GET /internal/trips/{code}`             | Lấy tuyến, giờ, giá, sơ đồ xe và tài xế được phân công |
| Trip → Booking | `POST /internal/bookings/booked-counts`  | Lấy số ghế đã đặt theo danh sách chuyến                |
| Trip → Booking | `GET /internal/reports/trip-sales`       | Tổng hợp vé bán và doanh thu                           |
| Trip → Booking | `GET /internal/trips/{code}/stop-counts` | Số khách đón/trả theo trạm                             |
| Trip → Booking | `POST /internal/bookings/trip-delayed`   | Gửi thông báo hoãn chuyến tới hành khách               |

Các endpoint trên là hợp đồng kiến trúc; controller, DTO, validation và xử lý lỗi phải thống nhất với service gọi. Thống nhất mã lỗi nghiệp vụ như `SEAT_UNAVAILABLE`, `HOLD_EXPIRED`, `INVALID_SEGMENT`, `PRICE_CHANGED`, `FORBIDDEN` để frontend xử lý nhất quán.

Booking đã cung cấp `POST /internal/bookings/booked-counts` với body danh sách mã chuyến, `GET /internal/reports/trip-sales?tripCodes=T001,T002` và `GET /internal/trips/{code}/stop-counts`. Cả ba trả envelope `{success,data}` và bắt buộc `X-Internal-Key`. Báo cáo tách doanh thu đã thu, số tiền đã hoàn và doanh thu ròng. Transport gọi trực tiếp cổng 8082; Gateway chặn `/internal/**`. Những endpoint nội bộ khác trong bảng cần phối hợp với phần phụ trách tương ứng trước khi sử dụng.

## 11. Nguyên tắc phát triển

1. Tuân thủ cấu trúc thư mục và trách nhiệm từng tầng. Trang ghép component; hook xử lý trạng thái; API module gọi server; controller nhận/trả HTTP; service xử lý nghiệp vụ; repository truy cập dữ liệu.
2. Tách kiểu dùng chung theo thực thể/nghiệp vụ để các thành viên dễ tìm và mở rộng. Chỉ gộp các kiểu ngắn, liên quan và chỉ dùng trong một feature.
3. Giữ nguyên theme, bố cục, font chữ và icon đã thống nhất. Ưu tiên Lucide để đồng bộ icon.
4. Chỉ thay đổi mã liên quan yêu cầu; xem xét phụ thuộc và kiểm tra tác động về kỹ thuật, logic, giao diện trước khi bàn giao.
5. Mỗi tệp mã nguồn có comment đầu tệp và các hàm/đoạn quan trọng có comment ngắn tiếng Việt dạng `// Chức năng`. Comment chỉ mô tả chức năng, không ghi lịch sử chỉnh sửa hoặc giải thích từng dòng. CSS/HTML dùng cú pháp comment hợp lệ; JSON không chèn comment.
6. Không commit secret và cấu hình local. Schema thay đổi qua migration; kiểm tra role ở backend; các API vé kiểm tra chủ sở hữu và các API tài xế kiểm tra chuyến được phân công.
7. Khi đổi hợp đồng API/type, cập nhật tất cả nơi sử dụng và kiểm tra build/test liên quan trước khi ghép mã.

## 12. Xử lý lỗi môi trường

| Hiện tượng                      | Kiểm tra                                                                                            |
| ------------------------------- | --------------------------------------------------------------------------------------------------- |
| Frontend không gọi được API     | Gateway đã chạy, đúng `VITE_API_BASE_URL`, CORS và route tới service                                |
| API trả 401/403                 | Hạn token, JWT secret HS256 khớp Auth, issuer/audience, role và quyền sở hữu dữ liệu                |
| Service không kết nối database  | Kiểm tra host, cổng, tên database, tài khoản và quyền MySQL. Với Compose, xem log của `mysql-init`. |
| Spring không nạp cấu hình local | Profile `local` đã bật, tệp `application-local.yml` đúng thư mục                                    |
| Auth không đọc cấu hình         | Environment `Development`, connection string MySQL và JWT secret                                    |
| Migration thất bại              | Phiên bản migration, quyền database và dữ liệu hiện có; không xóa database để xử lý tùy tiện        |
| PayOS không báo kết quả         | Cấu hình provider, chữ ký, mã đơn/số tiền và khả năng truy cập IPN URL từ bên ngoài                 |
| Cổng đã được sử dụng            | Xác định tiến trình dùng cổng và thống nhất cổng trong cấu hình các service                         |

## 13. Hướng dẫn chạy kiểm thử chuyển khoản thanh toán VietQR PayOS (Local Dev Test Flow)

Phần này hướng dẫn các thành viên cấu hình thông số API Key PayOS Sandbox và thực hiện chạy kiểm thử luồng thanh toán chuyển khoản VietQR tự động trên máy local.

### 13.1. Chuẩn bị thông số API Key PayOS Sandbox

Mỗi thành viên khi tự chạy dự án dưới máy cá nhân cần cấu hình bộ 3 mã khóa Sandbox PayOS do Trưởng nhóm cung cấp vào tệp cấu hình local (`application-local.yml`).

Các thông số bao gồm:

- `client-id`: Mã định danh ứng dụng PayOS Sandbox.
- `api-key`: Mã khóa kết nối API PayOS.
- `checksum-key`: Mã chữ ký bảo mật xác minh dữ liệu Webhook.

### 13.2. Cấu hình tệp `application-local.yml`

Mở tệp `backend/booking-service/src/main/resources/application-local.yml` và khai báo bộ thông số kết nối dưới khối `booking.payos`:

```yaml
booking:
  sales-enabled: true
  transport-zone: Asia/Ho_Chi_Minh
  payos:
    client-id: "DÁN_CLIENT_ID_VÀO_ĐÂY"
    api-key: "DÁN_API_KEY_VÀO_ĐÂY"
    checksum-key: "DÁN_CHECKSUM_KEY_VÀO_ĐÂY"
    return-url: http://localhost:5173/payment-result
    cancel-url: http://localhost:5173/booking
```

> ⚠️ **CẢNH BÁO BẢO MẬT**: Tệp `application-local.yml` đã được thêm vào `.gitignore`. Tuyệt đối không commit tệp chứa khóa bí mật thật lên Git repository.

### 13.3. Quy trình kích hoạt ngrok để nhận Webhook ( AI CHƯA CÓ NGROK THÌ TỰ CÀI TRÊN MICROSOFT STORE/WEB )

PayOS bắt buộc một đường dẫn HTTPS công khai trên Internet để gửi thông báo biến động số dư (Webhook) về Backend khi nhận được tiền.

1. Mở cửa sổ Terminal / PowerShell mới và chạy ngrok trỏ về cổng Backend Booking Service (`8082`):
   ```powershell
   ngrok http 8082
   ```
2. Sao chép đường dẫn HTTPS ở dòng `Forwarding` (Ví dụ: `https://xxxx-xx-xx.ngrok-free.app`).
3. Truy cập [Dashboard PayOS Sandbox](https://payos.vn) -> Mục **Cấu hình Webhook** -> Dán URL tiếp nhận:
   `https://xxxx-xx-xx.ngrok-free.app/payos/webhook`
   (Hoặc `/api/bookings/payments/payos/webhook`).

### 13.4. Khởi động Backend và Frontend

1. **Khởi động Backend Services**: Mở PowerShell tại thư mục `j2ee-project/backend/booking-service` và chạy script tự động:
   ```powershell
   .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
   ```
2. **Khởi động Frontend**: Mở cửa sổ Terminal tại thư mục `frontend/` và chạy:
   ```powershell
   cd frontend
   npm run dev
   ```
3. Trình duyệt mở tại `http://localhost:5173`.
