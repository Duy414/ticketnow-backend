# ticketnow-backend

Backend của ticketnow, hệ thống đặt vé sự kiện trực tuyến có chọn ghế, chia thành ba service.
Giao diện web nằm ở repo riêng: [ticketnow-frontend](https://github.com/Duy414/ticketnow-frontend). `ticketnow-frontend`.

## Hiện trạng

`account-service` đã có các chức năng tài khoản:

- Đăng ký, đăng nhập, làm mới token, đăng xuất. Nhập sai mật khẩu 5 lần liên tiếp thì bị khóa tạm 15 phút.
- Quên mật khẩu và đặt lại mật khẩu bằng link gửi qua email, có hạn 30 phút, dùng một lần.
- Xem, sửa hồ sơ và đổi mật khẩu.
- Quản lý người dùng, chỉ dành cho `ADMIN`: tìm kiếm, đổi vai trò, khóa và mở khóa.
- Bốn vai trò: `CUSTOMER`, `ORGANIZER`, `STAFF`, `ADMIN`. Tài khoản tự đăng ký luôn là `CUSTOMER`.

`event-service` và `booking-service` mới có bảng dữ liệu, chưa có API nghiệp vụ.

## Ba service

| Service | Cổng | Database | Phụ trách |
|---|---|---|---|
| `account-service` | 8081 | `ticketnow_account` | Tài khoản, đăng nhập, phân quyền |
| `event-service` | 8082 | `ticketnow_event` | Sự kiện, danh mục, địa điểm, sơ đồ ghế, giá vé |
| `booking-service` | 8083 | `ticketnow_booking` và Redis | Giữ ghế, đơn hàng, thanh toán, vé, soát vé, thống kê |

- Mỗi service chỉ đọc và ghi database của mình. Cần dữ liệu của service khác thì gọi API, không truy vấn thẳng database đó.
- Giữ ghế, thanh toán và phát hành vé nằm chung `booking-service` để dùng chung một transaction, tránh bán trùng ghế.

## Công nghệ

Java 21, Spring Boot 4.2, Spring Security, Spring Data JPA, Flyway, MySQL 8.4, Redis, Swagger (OpenAPI), JUnit.

## Cần cài trước (Windows)

Không cần Docker, cũng không cần cài Maven.

| Phần mềm | Cách cài |
|---|---|
| Git | `winget install Git.Git` |
| JDK 21 | `winget install EclipseAdoptium.Temurin.21.JDK` |
| MySQL 8.4 LTS | Tải bản MSI 8.4 tại <https://dev.mysql.com/downloads/mysql/> |
| Memurai Developer | `winget install -e --id Memurai.MemuraiDeveloper` |

- **MySQL:** cài xong thì chạy MySQL Configurator, giữ cổng 3306, chọn chạy như Windows service và đặt mật khẩu cho `root`. Nếu bộ cài báo thiếu Visual C++, chạy `winget install Microsoft.VCRedist.2015+.x64`.
- **Memurai:** phần mềm tương thích Redis, vì Redis không có bản chính thức chạy thẳng trên Windows. Nó chạy nền ở cổng 6379. Bản Developer chỉ dùng để phát triển và kiểm thử, máy chủ thật chạy Ubuntu nên dùng Redis.

Mở lại PowerShell rồi kiểm tra:

```powershell
java -version        # phải hiện 21
memurai-cli ping     # phải hiện PONG
```

## Tạo tài khoản MySQL (chỉ làm một lần)

Mở MySQL bằng tài khoản `root`:

```powershell
& "C:\Program Files\MySQL\MySQL Server 8.4\bin\mysql.exe" -u root -p
```

Dán các lệnh sau, thay `mat_khau_cua_ban` bằng mật khẩu bạn tự đặt:

```sql
CREATE USER 'ticketnow'@'localhost' IDENTIFIED BY 'mat_khau_cua_ban';
GRANT ALL PRIVILEGES ON `ticketnow\_%`.* TO 'ticketnow'@'localhost';
exit
```

Tài khoản này chỉ có quyền trên các database tên bắt đầu bằng `ticketnow_`. Các service tự tạo database của mình ở lần chạy đầu.

## Cách chạy (Windows, PowerShell)

1. Trong thư mục `ticketnow-backend`, tạo khóa cho `JWT_SECRET`. Lệnh in ra một chuỗi, hãy sao chép chuỗi đó:

   ```powershell
   $b = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
   ```

   Tạo file cấu hình rồi mở ra để điền:

   ```powershell
   Copy-Item .env.example .env
   notepad .env
   ```

   | Biến | Bắt buộc | Giá trị |
   |---|---|---|
   | `MYSQL_PASSWORD` | Có | Mật khẩu MySQL vừa đặt |
   | `JWT_SECRET` | Có, để trống thì `account-service` không khởi động được | Chuỗi vừa tạo |
   | `ADMIN_EMAIL`, `ADMIN_PASSWORD` | Không | Xem [Tạo ADMIN đầu tiên](#tạo-admin-đầu-tiên) |

   Không đưa `.env` lên Git. Các biến khác được giải thích trong `.env.example`.

2. Chạy cả ba service, mỗi service mở một cửa sổ riêng (lần đầu sẽ tải thư viện nên hơi lâu):

   ```powershell
   .\chay-tat-ca.cmd
   ```

3. Mở trình duyệt để kiểm tra, có `"status":"UP"` là đang hoạt động:

   | Service | Kiểm tra | Swagger |
   |---|---|---|
   | Tài khoản | <http://localhost:8081/api/account/health> | <http://localhost:8081/swagger-ui.html> |
   | Sự kiện | <http://localhost:8082/api/event/health> | <http://localhost:8082/swagger-ui.html> |
   | Đặt vé | <http://localhost:8083/api/booking/health> | <http://localhost:8083/swagger-ui.html> |

   Swagger của `account-service` có các API tài khoản. Hai service còn lại chưa có API nghiệp vụ.

Dừng một service bằng cách đóng cửa sổ của nó. Đóng cả ba cửa sổ trước khi chạy lại `chay-tat-ca.cmd`.

Khi chỉ sửa một service, chạy riêng service đó cho nhanh:

```powershell
.\mvnw.cmd -pl booking-service spring-boot:run
```

Trên macOS hoặc Linux, dùng `./mvnw` thay cho `.\mvnw.cmd` và chạy từng service ở một cửa sổ riêng.

## Tạo ADMIN đầu tiên

Đặt `ADMIN_EMAIL` và `ADMIN_PASSWORD` trong `.env` rồi khởi động lại `account-service`.

- Tài khoản chỉ được tạo khi database chưa có `ADMIN` nào. Đổi hai biến này về sau không đổi mật khẩu của `ADMIN` đã có.
- Dùng email chưa đăng ký. Email đã có tài khoản thì không được tự nâng quyền.
- Mật khẩu từ 8 ký tự, tối đa 72 byte, không dùng dấu `\` và chuỗi `${`.
- Không tạo được thì service vẫn chạy và ghi lý do trong log.

## Xem link đặt lại mật khẩu khi chưa có SMTP

Khi chưa đặt `MAIL_HOST` và `MAIL_FROM`, service vẫn chạy nhưng không gửi được email. Để thử trên máy, đóng cửa sổ `account-service` đang chạy rồi chạy lại với profile `dev`:

```powershell
.\mvnw.cmd -pl account-service spring-boot:run "-Dspring-boot.run.profiles=dev"
```

Gửi yêu cầu quên mật khẩu, link sẽ hiện trong cửa sổ này, ở dòng bắt đầu bằng `[dev]`. Mỗi tài khoản chỉ tạo được một link mỗi phút.

Không bật `dev` trên máy chủ thật, vì ai đọc được log sẽ đổi được mật khẩu của người khác.

## Chạy test

MySQL và Memurai phải đang chạy. Test dùng các database riêng có đuôi `_test` nên không đụng vào dữ liệu đang phát triển.

```powershell
.\mvnw.cmd test                       # cả ba service
.\mvnw.cmd -pl booking-service test   # một service
```

## Cấu trúc

```
pom.xml                    phiên bản và thư viện dùng chung
.env.example               mẫu cấu hình chung cho ba service
chay-tat-ca.cmd            chạy cả ba service trên Windows
account-service/
event-service/
booking-service/
  pom.xml                  thư viện riêng của service
  src/main/java/           code, trong đó SecurityConfig.java quy định API nào mở
  src/main/resources/
    application.yml        cấu hình, đọc giá trị từ .env
    db/migration/          file SQL tạo bảng của Flyway
  src/test/                kiểm thử
```

## Lỗi thường gặp

- **`Chưa đặt biến JWT_SECRET`:** điền `JWT_SECRET` trong `.env` theo bước 1 của phần Cách chạy.
- **`JAVA_HOME` sai hoặc không phải bản 21:** đặt biến môi trường `JAVA_HOME` trỏ tới thư mục JDK 21, rồi mở lại PowerShell.
- **`Access denied for user 'ticketnow'`:** `MYSQL_PASSWORD` trong `.env` chưa khớp với mật khẩu lúc tạo tài khoản.
- **`Communications link failure`:** MySQL chưa chạy. Mở ứng dụng Services của Windows và bật dịch vụ MySQL.
- **Health báo `redis` là `DOWN`:** mở Services và khởi động lại dịch vụ Memurai.
- **Cổng 3306 đã bị dùng:** thường do XAMPP hoặc một bản MySQL khác. Tắt bản đó, hoặc cài MySQL 8.4 ở cổng khác rồi sửa `MYSQL_PORT` trong `.env`.
- **Cổng 8081, 8082 hoặc 8083 đã bị dùng:** đổi cổng của service đó trong `.env`, rồi đổi địa chỉ tương ứng trong `.env` của frontend.
- **`chay-tat-ca.cmd` báo không xóa hoặc ghi được file `.jar`:** một cửa sổ service cũ vẫn đang mở. Đóng nó rồi chạy lại.
