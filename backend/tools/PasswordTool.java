import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * 密码哈希生成工具（运维用）。
 *
 * 用法：将 spring-security-crypto 与其日志依赖加入 classpath 后执行：
 *       java -cp "<依赖 classpath>" tools/PasswordTool.java 新密码
 * 输出： 把打印出来的哈希写进 sys_user.password 即可（BCrypt 自带盐，同一个密码每次结果不同）。
 */
public class PasswordTool {
    public static void main(String[] args) {
        if (args.length == 0) {
            System.err.println("用法: java PasswordTool <新密码>");
            return;
        }
        String raw = args[0];
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        String hash = encoder.encode(raw);
        System.out.println("明文: " + raw);
        System.out.println("哈希: " + hash);
        System.out.println("校验: " + encoder.matches(raw, hash));
    }
}
