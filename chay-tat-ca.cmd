@echo off
rem Dong goi roi chay ca ba service, moi service mot cua so rieng.
rem Dong cac cua so service cu truoc khi chay lai.
cd /d "%~dp0"

call mvnw.cmd -DskipTests package
if errorlevel 1 (
  echo Dong goi bi loi, xem thong bao o tren.
  pause
  exit /b 1
)

start "account-service" cmd /k java -jar account-service\target\account-service.jar
start "event-service" cmd /k java -jar event-service\target\event-service.jar
start "booking-service" cmd /k java -jar booking-service\target\booking-service.jar
