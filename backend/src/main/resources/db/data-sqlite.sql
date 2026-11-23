-- 初始化 13 项内置分类（与 docs/schema.sql 完全一致），重复启动幂等。
INSERT OR IGNORE INTO biz_category (id, name, type, icon, color, sort_order) VALUES
    (1,  '餐饮美食',   1, 'Utensils',       '#FF6B6B', 1),
    (2,  '零食饮料',   1, 'Coffee',         '#FFA94D', 2),
    (3,  '交通出行',   1, 'Bus',            '#4DABF7', 3),
    (4,  '学习资料',   1, 'BookOpen',       '#5C7CFA', 4),
    (5,  '生活日用',   1, 'ShoppingBag',    '#20C997', 5),
    (6,  '休闲娱乐',   1, 'Gamepad2',       '#9775FA', 6),
    (7,  '服饰美妆',   1, 'Shirt',          '#F06595', 7),
    (8,  '医疗健康',   1, 'HeartPulse',     '#FF8787', 8),
    (9,  '人情社交',   1, 'Users',          '#FCC419', 9),
    (10, '其他支出',   1, 'MoreHorizontal', '#868E96', 10),
    (11, '生活费',     2, 'Wallet',         '#2B8A3E', 1),
    (12, '兼职奖学金', 2, 'Award',          '#0CA678', 2),
    (13, '其他收入',   2, 'PlusCircle',     '#37B24D', 3);
