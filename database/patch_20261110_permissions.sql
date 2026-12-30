-- 权限修复补丁（2026-11-10）
-- 适用：已经建好库、不想整库重导的环境（H2 演示库无需执行，重启即用新 seed）。
-- 原则：只新增授权，不删除任何已有记录；执行前可用下面的 SELECT 先看现状。

-- 现状：每个角色已分配的权限点
-- SELECT r.role_id, r.role_name, GROUP_CONCAT(rp.permission_id ORDER BY rp.permission_id) AS permission_ids
-- FROM sys_role r LEFT JOIN sys_role_permission rp ON rp.role_id = r.id
-- GROUP BY r.role_id, r.role_name ORDER BY r.role_id;

-- 1) 景区管理员补「景区资源管理」：没有它，景区管理员连自己景区的资源都改不了，
--    这也是「已分配 3 项却只有 2 个菜单」的直接原因。
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT 2, 13 FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM sys_role_permission WHERE role_id = 2 AND permission_id = 13
);

-- 2) 说明：merchant:product:manage / order:view / settlement:view 现在各有独立页面
--    （商品上下架 / 订单查询 / 分成结算），商户与农户的 3 项权限会显示为 3 个菜单；
--    feedback:manage 对应「用户反馈」页；flow:dispatch 仍为预留权限（无接口、无界面）。
