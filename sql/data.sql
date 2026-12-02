INSERT INTO roles (nombre_rol, descripcion) VALUES
    ('ADMIN', 'Dueño del taller'),
    ('RECEPCIONISTA', 'Asesor que recibe el vehículo'),
    ('MECANICO', 'Mecánico que repara el vehículo'),
    ('JEFE_TALLER', 'Supervisor técnico y control de calidad'),
    ('CLIENTE', 'Dueño del vehículo')
ON CONFLICT (nombre_rol) DO NOTHING;

-- Catálogos de ejemplo: solo se siembran si la tabla está vacía, para que un renombre o cambio
-- de código hecho por el Admin no haga reaparecer el registro original en el siguiente arranque.
INSERT INTO servicios (nombre, descripcion, precio_base, activo)
SELECT v.nombre, v.descripcion, v.precio_base, TRUE
FROM (VALUES
    ('Cambio de aceite', 'Cambio de aceite y filtro de motor', 80000),
    ('Frenos', 'Revisión y ajuste del sistema de frenos', 60000),
    ('Alineación y balanceo', 'Alineación y balanceo de las cuatro llantas', 70000)
) AS v(nombre, descripcion, precio_base)
WHERE NOT EXISTS (SELECT 1 FROM servicios);

INSERT INTO repuestos (codigo, nombre, precio_unitario, stock, activo)
SELECT v.codigo, v.nombre, v.precio_unitario, v.stock, TRUE
FROM (VALUES
    ('REP-001', 'Pastillas de freno', 120000, 10),
    ('REP-002', 'Filtro de aceite', 25000, 30),
    ('REP-003', 'Bujía', 18000, 40)
) AS v(codigo, nombre, precio_unitario, stock)
WHERE NOT EXISTS (SELECT 1 FROM repuestos);

-- Usuarios de demostración (clave de todos: CarHARD2026*). El hash PBKDF2 se calculó una sola vez con
-- PasswordHasher y se guarda aquí como texto: ningún dato se carga desde Java.
INSERT INTO usuarios (nombre_completo, nombre_usuario, password_hash, activo, debe_cambiar_clave, id_rol)
SELECT v.nombre_completo, v.nombre_usuario, v.password_hash, TRUE, FALSE, r.id_rol
FROM (VALUES
    ('Administrador del taller', 'admin', 'pbkdf2$120000$1Q4d7Dp+/6l1D/0KDywYhg==$70nEK4256Fh2Tzir1JbhqgANQN9UKV9u/gnU7nTE8DQ=', 'ADMIN'),
    ('Recepcionista de prueba', 'recepcionista', 'pbkdf2$120000$ryZFugj5bZH/TF2hLrfN2Q==$rTmVosAzbMfrzqSEsJvxOlR9MpiqNuhfN+fJyhr1g3M=', 'RECEPCIONISTA'),
    ('Mecanico de prueba', 'mecanico', 'pbkdf2$120000$P4aVWoWrB7xfp7azLP2kEw==$CgxgSS3JPX/JGgx6SqaI6uxaACAZa0symPCh13vsdQE=', 'MECANICO'),
    ('Jefe de taller de prueba', 'jefe', 'pbkdf2$120000$Dg1pMqBrvGW+G9193pfplw==$+iqAUcUTJqoNjvAQWBWraBlnRthI/9umeqnBtkgWJUQ=', 'JEFE_TALLER'),
    ('Cliente Demo', 'cliente.demo', 'pbkdf2$120000$+Ak/V+ZiP0qMmMeHVAuZOg==$xmvbxD/NwbSq8X4BGXhG/MMN7tD6/bT5CmMZ/0s4QA0=', 'CLIENTE')
) AS v(nombre_completo, nombre_usuario, password_hash, rol)
JOIN roles r ON r.nombre_rol = v.rol
ON CONFLICT (nombre_usuario) DO NOTHING;

INSERT INTO clientes (documento, nombres, telefono, direccion, id_usuario)
SELECT '1000000001', 'Cliente Demo', '3000000000', 'Bucaramanga', u.id_usuario
FROM usuarios u
WHERE u.nombre_usuario = 'cliente.demo'
ON CONFLICT DO NOTHING;
