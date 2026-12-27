-- 在空库或具有兼容表结构的课程项目 MySQL 数据库中执行。
-- 旧数据库不会因 CREATE TABLE IF NOT EXISTS 自动补充 role 和 publication_status 列，执行前请先完成对应迁移。
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS users (
    id INT UNSIGNED NOT NULL AUTO_INCREMENT,
    username VARCHAR(32) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    display_name VARCHAR(50) NOT NULL,
    bio VARCHAR(200) DEFAULT NULL,
    role VARCHAR(16) NOT NULL DEFAULT 'STUDENT',
    PRIMARY KEY (id),
    UNIQUE KEY uk_users_username (username),
    CONSTRAINT chk_users_role CHECK (role IN ('STUDENT', 'ADMIN'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS activities (
    id INT UNSIGNED NOT NULL AUTO_INCREMENT,
    title VARCHAR(100) NOT NULL,
    college VARCHAR(100) NOT NULL,
    category VARCHAR(32) NOT NULL,
    image_url VARCHAR(255) NOT NULL,
    start_at DATETIME NOT NULL,
    end_at DATETIME NOT NULL,
    location VARCHAR(100) NOT NULL,
    description TEXT NOT NULL,
    organizer VARCHAR(100) NOT NULL,
    registration_deadline DATETIME DEFAULT NULL,
    capacity INT UNSIGNED DEFAULT NULL,
    publication_status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
    PRIMARY KEY (id),
    KEY idx_activities_start_at (start_at),
    KEY idx_activities_publication_start (publication_status, start_at, id),
    CONSTRAINT chk_activities_display_fields CHECK (
        CHAR_LENGTH(title) > 0
        AND CHAR_LENGTH(college) > 0
        AND CHAR_LENGTH(category) > 0
        AND CHAR_LENGTH(location) > 0
        AND CHAR_LENGTH(organizer) > 0
    ),
    CONSTRAINT chk_activities_image_url CHECK (
        CHAR_LENGTH(image_url) > 0
        AND NOT REGEXP_LIKE(image_url, '[^!-~]', 'c')
        AND LOCATE(CHAR(92), image_url) = 0
        AND (
            (LEFT(image_url, 1) = '/' AND LEFT(image_url, 2) <> '//')
            OR REGEXP_LIKE(image_url, '^https?://[^/?#]', 'i')
        )
    ),
    CONSTRAINT chk_activities_time CHECK (end_at > start_at),
    CONSTRAINT chk_activities_deadline
        CHECK (registration_deadline IS NULL OR registration_deadline <= start_at),
    CONSTRAINT chk_activities_capacity CHECK (capacity IS NULL OR capacity > 0),
    CONSTRAINT chk_activities_publication_status
        CHECK (publication_status IN ('DRAFT', 'PUBLISHED', 'UNPUBLISHED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS user_activity (
    user_id INT UNSIGNED NOT NULL,
    activity_id INT UNSIGNED NOT NULL,
    registered_at DATETIME NOT NULL,
    PRIMARY KEY (user_id, activity_id),
    KEY idx_user_activity_activity_id (activity_id),
    CONSTRAINT fk_user_activity_user
        FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_user_activity_activity
        FOREIGN KEY (activity_id) REFERENCES activities (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS user_activity_favorites (
    user_id INT UNSIGNED NOT NULL,
    activity_id INT UNSIGNED NOT NULL,
    favorited_at DATETIME NOT NULL,
    PRIMARY KEY (user_id, activity_id),
    KEY idx_user_favorites_recent (user_id, favorited_at DESC, activity_id),
    KEY idx_user_favorites_activity (activity_id),
    CONSTRAINT fk_user_favorites_user
        FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_user_favorites_activity
        FOREIGN KEY (activity_id) REFERENCES activities (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS user_activity_views (
    user_id INT UNSIGNED NOT NULL,
    activity_id INT UNSIGNED NOT NULL,
    last_viewed_at DATETIME NOT NULL,
    PRIMARY KEY (user_id, activity_id),
    KEY idx_user_views_recent (user_id, last_viewed_at DESC, activity_id),
    KEY idx_user_views_activity (activity_id),
    CONSTRAINT fk_user_views_user
        FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_user_views_activity
        FOREIGN KEY (activity_id) REFERENCES activities (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

START TRANSACTION;

-- 课程演示和本地联调账号的登录信息见 docs/database.md。
-- 同名账号已存在时保留其当前密码和个人资料，并同步为脚本中声明的角色。
INSERT INTO users (username, password_hash, display_name, bio, role)
VALUES
    (
        'demo_admin',
        '{pbkdf2@SpringSecurity_v5_8}594d824133c6fd4e3ea96efb852b11fcc6b32fd1dccd2f21db9e5dd5bbba51caff7cf70a1c754e7557978ed098da57c1',
        '测试管理员',
        '用于校园活动平台管理端联调。',
        'ADMIN'
    ),
    (
        'demo_student_1',
        '{pbkdf2@SpringSecurity_v5_8}c2829801f50a84d4a187516e4a1ce80676c1c8306c44aa80255796931857850826dcbcd5c436b506de59b643f104b76d',
        '测试学生一',
        '用于校园活动平台联调。',
        'STUDENT'
    ),
    (
        'demo_student_2',
        '{pbkdf2@SpringSecurity_v5_8}7305ce0d2021994aee8102953b2f81e942b16335072cbb5f8a9b706aad515742a957000b9daac71dfef36373368bc0d6',
        '测试学生二',
        NULL,
        'STUDENT'
    )
ON DUPLICATE KEY UPDATE role = VALUES(role);

-- 所有活动时间以 UTC 写入。Asia/Shanghai 的次日 14:00 对应 UTC 06:00。
SET @seed_now_utc = UTC_TIMESTAMP();
SET @seed_tomorrow_afternoon_utc = TIMESTAMP(
    DATE(@seed_now_utc + INTERVAL 8 HOUR) + INTERVAL 1 DAY,
    '06:00:00'
);

-- 测试活动使用固定编号。重复执行时保留已有活动的时间、名额、发布状态和资料。
-- 101 与 102 重叠，103 在 101 结束时开始。
INSERT INTO activities (
    id, title, college, category, image_url, start_at, end_at, location,
    description, organizer, registration_deadline, capacity, publication_status
)
VALUES
    (
        101, '校园摄影分享会', '软件工程学院', '讲座', '/images/photography-talk.jpg',
        @seed_tomorrow_afternoon_utc, @seed_tomorrow_afternoon_utc + INTERVAL 2 HOUR,
        '教学楼 A101',
        '摄影协会成员分享校园拍摄的构图与用光经验，并邀请同学交流作品。',
        '学生摄影协会', @seed_tomorrow_afternoon_utc - INTERVAL 2 HOUR, 30, 'PUBLISHED'
    ),
    (
        102, '校史馆导览', '历史文化学院', '参观', '/images/campus-history.jpg',
        @seed_tomorrow_afternoon_utc + INTERVAL 1 HOUR, @seed_tomorrow_afternoon_utc + INTERVAL 2 HOUR,
        '校史馆一楼大厅',
        '跟随讲解员参观校史展厅，了解学校沿革和珍藏照片背后的故事。',
        '校史馆', NULL, 15, 'PUBLISHED'
    ),
    (
        103, '活动照片整理工作坊', '软件工程学院', '实践', '/images/photo-workshop.jpg',
        @seed_tomorrow_afternoon_utc + INTERVAL 2 HOUR, @seed_tomorrow_afternoon_utc + INTERVAL 4 HOUR,
        '学生发展中心 201 室',
        '学习筛选、整理和基础修整活动照片，可自带几张照片现场练习。',
        '学生摄影协会', NULL, NULL, 'PUBLISHED'
    ),
    (
        104, '校园合唱开放排练', '音乐学院', '文艺', '/images/choir-rehearsal.jpg',
        @seed_now_utc - INTERVAL 30 MINUTE, @seed_now_utc + INTERVAL 90 MINUTE,
        '大学生活动中心排练厅',
        '由合唱团成员带领完成热身练习，并体验声部配合。',
        '学生合唱团', NULL, 40, 'PUBLISHED'
    ),
    (
        105, '图书馆检索入门', '教育学院', '讲座', '/images/library-search.jpg',
        @seed_now_utc - INTERVAL 2 DAY,
        @seed_now_utc - INTERVAL 2 DAY + INTERVAL 1 HOUR,
        '图书馆信息素养教室',
        '图书馆馆员演示馆藏检索、电子资源访问和常用数据库查询。',
        '校图书馆', NULL, 60, 'PUBLISHED'
    ),
    (
        106, '校园科技展导览', '软件工程学院', '参观', '/images/campus-tech-exhibition.jpg',
        @seed_tomorrow_afternoon_utc + INTERVAL 1 DAY,
        @seed_tomorrow_afternoon_utc + INTERVAL 1 DAY + INTERVAL 2 HOUR,
        '创新创业中心展厅',
        '参观学生团队的创新项目，由参展同学介绍作品并现场答疑。',
        '创新创业中心', @seed_now_utc - INTERVAL 1 HOUR, 25, 'PUBLISHED'
    ),
    (
        107, '档案馆馆藏体验', '历史文化学院', '参观', '/images/archive-visit.jpg',
        @seed_tomorrow_afternoon_utc + INTERVAL 2 DAY,
        @seed_tomorrow_afternoon_utc + INTERVAL 2 DAY + INTERVAL 1 HOUR,
        '校档案馆接待处',
        '在档案馆老师的引导下了解历史档案的编目和保存方式。',
        '校档案馆', NULL, 1, 'PUBLISHED'
    ),
    (
        108, '校园地图徒步', '体育学院', '运动', '/images/campus-walk.jpg',
        @seed_now_utc + INTERVAL 1 HOUR, @seed_now_utc + INTERVAL 2 HOUR,
        '主校门广场',
        '从主校门出发沿校园步道徒步，途中介绍适合自习和运动的场地。',
        '校园徒步社', NULL, NULL, 'PUBLISHED'
    )
ON DUPLICATE KEY UPDATE id = activities.id;

COMMIT;
