package elm.account.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface RegistrationOutboxMapper {

    @Insert("INSERT INTO registration_outbox (user_id) VALUES (#{id})")
    void enqueue(@Param("id") Long userId);

    @Select("SELECT user_id FROM registration_outbox ORDER BY user_id LIMIT 100")
    List<Long> nextBatch();

    @Delete("DELETE FROM registration_outbox WHERE user_id = #{id}")
    void acknowledge(@Param("id") Long userId);
}
