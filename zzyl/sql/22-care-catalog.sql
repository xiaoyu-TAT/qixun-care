-- 本机可选增量。09 之后由 bin/prepare-care.py 在同一连接中提供 care_image 并执行。
-- 只补齐初始化的两类房型、两项服务，在原有楼层分配新房间。已有房间、定价和入住不重建。
SET NAMES utf8mb4;
CREATE TEMPORARY TABLE care_type (
    name VARCHAR(50) PRIMARY KEY, asset VARCHAR(50), beds INT, fee INT, intro VARCHAR(255)
) DEFAULT CHARSET=utf8mb4;
INSERT INTO care_type VALUES
('舒适单人间','普通单人间',1,3600,'独立卫浴，窗边设有阅读椅和书桌，适合习惯独处、作息固定的长者。'),
('标准双人间','双人间',2,2400,'两张单床分设床头柜，共用独立卫浴，靠窗的书桌可供读报、写字。'),
('标准三人间','三人间',3,1850,'三张单床沿墙摆放，中间留出通道，床头配有独立照明。'),
('四人间','四人间',4,1480,'四个床位分组布置，个人用品分柜收纳，适合喜欢与同伴交流的长者。'),
('特护单人间','特护房',1,4200,'配有可调节护理床和床栏，床侧留出照护人员操作及轮椅停靠空间。'),
('景观单人间','豪华单人间',1,4650,'整面采光窗旁设有长沙发和茶几，家人探望时可在房内小坐。'),
('阳台双人间','豪华双人间',2,2980,'双床间留有通道，临窗设休闲区，推拉门外连通生活阳台。'),
('舒适三人间','豪华三人间',3,2250,'三床分区，房内设独立洗漱区和储物柜，方便分时洗漱和整理衣物。'),
('单人套房','单人套房',1,5600,'卧室外设会客区，窗旁配有扶手椅和脚凳，午休和会客互不打扰。'),
('双人套房','双人套房',2,3400,'两张单床共用一处起居区，设有沙发和茶几，适合夫妻或亲友同住。');

CREATE TEMPORARY TABLE care_service (
    seq INT PRIMARY KEY, name VARCHAR(50), asset VARCHAR(50), fee INT, unit VARCHAR(8), detail VARCHAR(255)
) DEFAULT CHARSET=utf8mb4;
INSERT INTO care_service VALUES
(1,'晨间清洁','洗脸',15,'次','按长者起床时间备好个人洗漱用品，协助洗脸、梳头，清洁后归置毛巾和脸盆。'),
(2,'协助进餐','助餐',10,'次','核对餐卡与饮食偏好，协助摆放餐具、分餐，餐后整理桌面并记录进餐量。'),
(3,'整理床铺','整体床铺',12,'次','趁长者离床活动时平整床单和被褥，发现污渍及时换洗，常用物品放回手边。'),
(4,'洗发护理','洗头',25,'次','根据活动能力安排坐位或床旁洗发，提前确认水温，洗后擦干头发并整理衣领。'),
(5,'足部清洁','洗脚',18,'次','使用个人专用足盆和毛巾，协助清洗、擦干双脚，更换干净袜子。'),
(6,'协助沐浴','助浴',68,'次','预约浴室，备齐换洗衣物，协助进出浴室、洗浴和更衣，全程保护隐私。'),
(7,'修剪指甲','修剪指甲',16,'次','使用清洁的个人工具，按长者意愿修剪并磨平指甲边缘，结束后清洁双手。'),
(8,'衣物清洗','衣物清洁',20,'袋','收取衣物时核对姓名和件数，分类洗涤、晾晒，折好后送回房间并当面核对。'),
(9,'陪伴谈心','谈心',30,'次','留出约半小时安静交谈，陪长者读报、聊近况，经本人同意后向家属转达生活需求。'),
(10,'康复活动陪护','复建运动',48,'次','按既定康复安排陪同到活动室，协助取放辅具，结束后陪同返回并登记参与情况。'),
(11,'翻身拍背','翻身拍背',22,'次','由护理人员按个人照护安排协助调整卧位，服务后整理床单，记录时间及长者反馈。'),
(12,'公共区域保洁','公共空间清洁',36,'次','清洁楼层活动室、扶手和共用桌椅，湿拖前放置提示牌，地面干燥后恢复通行。');

-- 新房与新计划先按业务名称匹配，只为此次新建的记录写入明细。
CREATE TEMPORARY TABLE care_room (code CHAR(3) PRIMARY KEY, type_name VARCHAR(50)) DEFAULT CHARSET=utf8mb4;
INSERT INTO care_room VALUES
('103','特护单人间'),('104','标准三人间'),('105','四人间'),('106','舒适三人间'),
('203','阳台双人间'),('204','景观单人间'),('205','单人套房'),('206','双人套房');

CREATE TEMPORARY TABLE care_plan (
    seq INT PRIMARY KEY, name VARCHAR(50), level_name VARCHAR(50), fee INT, detail VARCHAR(255)
) DEFAULT CHARSET=utf8mb4;
INSERT INTO care_plan VALUES
(2,'自主生活支持','四级护理等级',880,'以自主生活为主，提供床铺整理、衣物洗护和定期陪伴。'),
(3,'生活协助计划','三级护理等级',1580,'协助日常洗漱、更衣和沐浴，安排定期洗发、修甲和衣物收送。'),
(4,'日常起居与活动陪护','二级护理等级',2180,'日常协助用餐、清洁和沐浴，按周安排活动陪护及谈心。'),
(5,'全日生活照料','一级护理等级',2950,'早晚协助个人清洁，三餐提供进餐支持，按照护安排协助更换卧位。'),
(6,'床旁专护计划','特级护理等级',3860,'以床旁照护为主，分时段安排进餐、清洁、体位照护及床品整理。');

CREATE TEMPORARY TABLE care_schedule (
    plan_no INT, item_no INT, at_time TIME, cycle INT, frequency INT, PRIMARY KEY(plan_no,item_no)
);
-- 周期沿用护理计划的天、周、月编码，时间为每周期首次执行时间。
INSERT INTO care_schedule VALUES
(2,3,'08:40',0,1),(2,8,'09:30',1,2),(2,9,'15:00',1,1),
(3,1,'07:20',0,1),(3,3,'08:30',0,1),(3,4,'10:00',1,2),(3,6,'15:30',1,2),
(3,7,'10:30',2,2),(3,8,'09:00',1,3),
(4,1,'07:10',0,1),(4,2,'07:40',0,3),(4,3,'08:20',0,1),(4,5,'19:30',0,1),
(4,6,'14:30',1,2),(4,8,'09:15',1,3),(4,9,'16:10',1,2),(4,10,'10:00',1,3),
(5,1,'06:50',0,1),(5,2,'07:30',0,3),(5,3,'08:10',0,1),(5,4,'09:40',1,2),
(5,5,'19:00',0,1),(5,6,'14:00',1,2),(5,7,'10:20',2,2),(5,8,'09:00',0,1),
(5,9,'15:40',1,3),(5,11,'08:30',0,3),
(6,1,'06:30',0,1),(6,2,'07:20',0,3),(6,3,'08:00',0,2),(6,4,'10:00',1,2),
(6,5,'18:40',0,1),(6,7,'10:30',2,2),(6,8,'09:00',0,1),(6,9,'15:20',0,1),(6,11,'06:00',0,6);

START TRANSACTION;
UPDATE floor SET remark=NULL WHERE name IN ('1楼','2楼') AND remark='教学示例';
UPDATE room SET remark=NULL WHERE code IN ('101','102','201','202') AND remark='教学示例';
UPDATE bed SET remark=NULL WHERE bed_number IN ('101-1','102-1','102-2','201-1','202-1','202-2') AND remark='教学示例';

UPDATE room_type t JOIN care_type c ON c.name=t.name JOIN care_image a ON a.asset=c.asset
SET t.photo=COALESCE(NULLIF(t.photo,''),a.path),
    t.introduction=IF(t.introduction IN ('单床，独立卫浴','双床，独立卫浴'),c.intro,t.introduction),
    t.remark=NULL
WHERE t.bed_count=c.beds AND (t.remark='教学示例' OR
    (t.remark IS NULL AND t.name IN ('舒适单人间','标准双人间') AND t.photo IS NULL
     AND t.introduction IN ('单床，独立卫浴','双床，独立卫浴') AND t.update_by IS NULL));
INSERT INTO room_type (name,bed_count,price,introduction,photo,create_by)
SELECT c.name,c.beds,c.fee,c.intro,a.path,'admin'
FROM care_type c JOIN care_image a ON a.asset=c.asset
WHERE NOT EXISTS (SELECT 1 FROM room_type t WHERE t.name=c.name)
ORDER BY c.beds,c.fee;

DELETE c FROM care_room c JOIN room r ON r.code=c.code;
INSERT INTO room (floor_id,room_type_id,code,sort,create_by)
SELECT f.id,t.id,c.code,RIGHT(c.code,2),'admin'
FROM care_room c JOIN floor f ON f.name=CONCAT(LEFT(c.code,1),'楼')
JOIN room_type t ON t.name=c.type_name JOIN care_type ct ON ct.name=t.name AND ct.beds=t.bed_count
WHERE t.status=1 ORDER BY c.code;
INSERT INTO bed (room_id,bed_number,sort,create_by)
SELECT r.id,CONCAT(r.code,'-',s.n),s.n,'admin'
FROM care_room c JOIN room r ON r.code=c.code JOIN room_type t ON t.id=r.room_type_id
JOIN (SELECT 1 n UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4) s ON s.n<=t.bed_count
ORDER BY r.code,s.n;

UPDATE nursing_project p JOIN care_service c ON c.name=p.name JOIN care_image a ON a.asset=c.asset
SET p.image=COALESCE(NULLIF(p.image,''),a.path),
    p.nursing_requirement=COALESCE(NULLIF(p.nursing_requirement,''),c.detail),p.remark=NULL
WHERE p.remark='教学示例' OR (p.remark IS NULL AND p.name IN ('晨间清洁','协助进餐')
    AND p.nursing_requirement IS NULL AND p.image IS NULL AND p.update_by IS NULL);
INSERT INTO nursing_project (name,order_no,price,unit,image,nursing_requirement,status,create_by)
SELECT c.name,c.seq,c.fee,c.unit,a.path,c.detail,1,'1'
FROM care_service c JOIN care_image a ON a.asset=c.asset
WHERE NOT EXISTS (SELECT 1 FROM nursing_project p WHERE p.name=c.name) ORDER BY c.seq;

UPDATE nursing_plan SET remark=NULL WHERE plan_name='日常照护计划' AND remark='教学示例';
UPDATE nursing_level SET remark=NULL WHERE name='基础照护' AND remark='教学示例';
DELETE c FROM care_plan c LEFT JOIN nursing_plan p ON p.plan_name=c.name LEFT JOIN nursing_level l ON l.name=c.level_name
WHERE p.id IS NOT NULL OR l.id IS NOT NULL;
INSERT INTO nursing_plan (sort_no,plan_name,status,create_by)
SELECT seq,name,1,1 FROM care_plan ORDER BY seq;
INSERT INTO nursing_project_plan (plan_id,project_id,execute_time,execute_cycle,execute_frequency,create_by)
SELECT p.id,j.id,s.at_time,s.cycle,s.frequency,1
FROM care_plan c JOIN nursing_plan p ON p.plan_name=c.name JOIN care_schedule s ON s.plan_no=c.seq
JOIN care_service i ON i.seq=s.item_no JOIN nursing_project j ON j.name=i.name
ORDER BY c.seq,s.at_time;
INSERT INTO nursing_level (name,plan_id,fee,status,description,create_by)
SELECT c.level_name,p.id,c.fee,1,c.detail,1 FROM care_plan c JOIN nursing_plan p ON p.plan_name=c.name ORDER BY c.seq;

SELECT COUNT(*) AS room_photos FROM room_type WHERE NULLIF(photo,'') IS NOT NULL;
SELECT COUNT(*) AS project_images FROM nursing_project WHERE NULLIF(image,'') IS NOT NULL;
SELECT COUNT(*) AS rooms, SUM(bed_count) AS capacity FROM room r JOIN room_type t ON r.room_type_id=t.id;
SELECT COUNT(*) AS beds FROM bed;
COMMIT;
