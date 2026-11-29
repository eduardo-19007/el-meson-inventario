@echo off
cd /d "%~dp0"
echo Iniciando backend de El Meson en http://localhost:8080
echo Mantenga abierta esta ventana.
echo Para la interfaz, abra otra terminal en la carpeta frontend y ejecute npm start.
call mvnw.cmd spring-boot:run
if errorlevel 1 (
  echo No se pudo iniciar el backend. Revise el error mostrado arriba.
  pause
)