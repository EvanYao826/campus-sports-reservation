package com.campus.sports.mapper;

import com.campus.sports.dto.VenueSettings.*;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
public interface VenueSettingsMapper {
    @Select("""
            SELECT c.id, c.category_name AS name, c.image, COUNT(v.id) AS venue_count
            FROM venue_category c LEFT JOIN venue v ON v.category_id=c.id GROUP BY c.id ORDER BY c.id
            """)
    List<CategoryItem> categories();

    @Select("SELECT COUNT(*) FROM venue_category WHERE id=#{id}")
    boolean hasCategory(long id);

    // 新增分类与场地均在 RoleService.lockAdmin 持锁期间分配编号，兼容演示库的手工主键。
    @Select("SELECT COALESCE(MAX(id),0)+1 FROM venue_category")
    long nextCategory();

    @Select("SELECT COALESCE(MAX(id),0)+1 FROM venue")
    long nextVenue();

    @Insert("INSERT INTO venue_category(id,category_name,image) VALUES (#{id},#{item.name},#{item.image})")
    void createCategory(long id, Category item);

    @Update("UPDATE venue_category SET category_name=#{item.name}, image=#{item.image} WHERE id=#{id}")
    void updateCategory(long id, Category item);

    @Delete("DELETE FROM venue_category WHERE id=#{id} AND NOT EXISTS (SELECT 1 FROM venue WHERE category_id=#{id})")
    int deleteCategory(long id);

    @Select("SELECT COUNT(*) FROM venue_manager WHERE user_id=#{user} AND venue_id=#{id}")
    boolean assigned(long user, long id);

    @Select("SELECT category_id,venue_name AS name,location,indoor,description,image,details_revision AS revision FROM venue WHERE id=#{id}")
    Details details(long id);

    @Insert("""
            INSERT INTO venue(id,category_id,venue_name,location,indoor,description,image,status,pricing_type)
            VALUES (#{id},#{d.categoryId},#{d.name},#{d.location},#{d.indoor},#{d.description},#{d.image},'CLOSED','FREE')
            """)
    void createVenue(long id, Details d);

    @Update("""
            UPDATE venue SET category_id=#{d.categoryId},venue_name=#{d.name},location=#{d.location},
                indoor=#{d.indoor},description=#{d.description},image=#{d.image},details_revision=details_revision+1
            WHERE id=#{id} AND details_revision=#{d.revision}
            """)
    int updateVenue(long id, Details d);

    record Photo(byte[] content) {}

    @Select("SELECT content FROM venue_photo WHERE image_key=#{key}")
    Photo photo(String key);

    @Delete("DELETE FROM venue_photo WHERE venue_id=#{id}")
    void removePhoto(long id);

    @Insert("INSERT INTO venue_photo(venue_id,image_key,content) VALUES(#{id},#{key},#{content})")
    void addPhoto(long id, String key, byte[] content);

    @Insert("""
            INSERT INTO user_notice(reservation_id,kind,message)
            SELECT id,'LOCATION_UPDATED',IF(location_snapshot IS NULL,'场地地址已更新，原址未记录，请联系场馆核实。',
                '场地资料已更新，本单仍按预约时的地点履约，请查看订单详情。如有疑问请联系场馆。')
            FROM reservation WHERE venue_id=#{id} AND end_time>NOW()
              AND (status='CONFIRMED' OR (status='PENDING_PAYMENT' AND expire_time>NOW()))
            """)
    void notifyAddressChange(long id);

    record Revisions(int scheduleRevision, int pricesRevision) {}

    @Select("SELECT schedule_revision,prices_revision FROM venue WHERE id=#{id}")
    Revisions revisions(long id);

    @Update("UPDATE venue SET schedule_revision=schedule_revision+1 WHERE id=#{id} AND schedule_revision=#{revision}")
    int advanceSchedule(long id, Integer revision);

    @Select("SELECT week_day,start_time,end_time FROM venue_schedule WHERE venue_id=#{id} ORDER BY week_day,start_time")
    List<Weekly> weekly(long id);

    @Select("SELECT special_date,start_time,end_time FROM venue_calendar WHERE venue_id=#{id} ORDER BY special_date")
    List<Special> special(long id);

    @Delete("DELETE FROM venue_schedule WHERE venue_id=#{id}")
    void clearWeekly(long id);

    @Delete("DELETE FROM venue_calendar WHERE venue_id=#{id}")
    void clearSpecial(long id);

    @Insert("""
            INSERT INTO venue_schedule(venue_id,week_day,start_time,end_time)
            VALUES (#{id},#{w.weekDay},#{w.startTime},#{w.endTime})
            """)
    void addWeekly(long id, Weekly w);

    @Insert("""
            INSERT INTO venue_calendar(venue_id,special_date,start_time,end_time)
            VALUES (#{id},#{s.specialDate},#{s.startTime},#{s.endTime})
            """)
    void addSpecial(long id, Special s);

    @Select("SELECT pricing_type FROM venue WHERE id=#{id}")
    String pricingType(long id);

    @Select("""
            SELECT day_type,effective_date,end_date,start_time,end_time,unit_price
            FROM venue_price_rule WHERE venue_id=#{id} ORDER BY effective_date,day_type,start_time
            """)
    List<Rate> rates(long id);

    @Update("UPDATE venue SET pricing_type=#{type},prices_revision=prices_revision+1 WHERE id=#{id} AND prices_revision=#{revision}")
    int updatePricingType(long id, String type, Integer revision);

    @Delete("DELETE FROM venue_price_rule WHERE venue_id=#{id}")
    void clearRates(long id);

    @Insert("""
            INSERT INTO venue_price_rule(venue_id,day_type,effective_date,end_date,start_time,end_time,unit_price)
            VALUES (#{id},#{r.dayType},#{r.effectiveDate},#{r.endDate},#{r.startTime},#{r.endTime},#{r.unitPrice})
            """)
    void addRate(long id, Rate r);

    @Select("SELECT policy_revision AS revision,advance_days,min_minutes,max_minutes,payment_minutes,cancel_minutes FROM venue WHERE id=#{id}")
    Policy policy(long id);

    @Update("""
            UPDATE venue SET advance_days=#{p.advanceDays},min_minutes=#{p.minMinutes},max_minutes=#{p.maxMinutes},
                payment_minutes=#{p.paymentMinutes},cancel_minutes=#{p.cancelMinutes},policy_revision=policy_revision+1
            WHERE id=#{id} AND policy_revision=#{p.revision}
            """)
    int updatePolicy(long id, Policy p);
}
