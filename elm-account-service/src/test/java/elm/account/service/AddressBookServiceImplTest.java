package elm.account.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;

import elm.account.dto.AddressBookDTO;
import elm.account.entity.AddressBook;
import elm.account.mapper.AddressBookMapper;
import elm.account.service.impl.AddressBookServiceImpl;
import elm.common.LoginUser;
import elm.common.UserContext;
import elm.common.UserRole;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 收货地址服务单元测试。
 *
 * <p>作业 §四 六个模块里没有单列地址模块，但 orders 表的 consignee / phone / region / address_detail 四个快照字段均为 NOT
 * NULL，没有地址簿就无法下单， 故并入 M6 订单模块。
 *
 * <p>两条贯穿全类的约束： 一、每个用户至多一条默认地址——新增或设置默认时都要先清掉旧的； 二、所有按 id 的操作都要校验属主，reggie 原版的
 * AddressBookController 任何登录用户都能读写任意地址（清单里的 G10 越权漏洞）。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("收货地址服务 AddressBookService")
class AddressBookServiceImplTest {

    private static final long CURRENT_USER = 1L;
    private static final long OTHER_USER = 999L;
    private static final long ADDRESS_ID = 30L;

    @Mock private AddressBookMapper addressBookMapper;

    @InjectMocks private AddressBookServiceImpl addressBookService;

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant =
                new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, AddressBook.class);
    }

    @BeforeEach
    void login() {
        UserContext.setCurrentUser(new LoginUser(CURRENT_USER, UserRole.CUSTOMER));
    }

    @AfterEach
    void logout() {
        UserContext.remove();
    }

    // ---------------- 新增 ----------------

    @Test
    @DisplayName("新增地址归属当前登录用户，不取请求体里的 userId")
    void create_takesUserIdFromContext() {
        addressBookService.create(dto());

        ArgumentCaptor<AddressBook> captor = ArgumentCaptor.forClass(AddressBook.class);
        verify(addressBookMapper, times(1)).insert(captor.capture());
        assertEquals(CURRENT_USER, captor.getValue().getUserId());
    }

    @Test
    @DisplayName("未指定是否默认时按非默认处理")
    void create_defaultsToNonDefault() {
        AddressBookDTO dto = dto();
        dto.setDefaultAddress(null);

        addressBookService.create(dto);

        ArgumentCaptor<AddressBook> captor = ArgumentCaptor.forClass(AddressBook.class);
        verify(addressBookMapper).insert(captor.capture());
        assertEquals(
                0, captor.getValue().getDefaultAddress(), "is_default 不能为 null，DB 该列有 CHECK 约束");
    }

    @Test
    @DisplayName("新增默认地址时先取消原有默认地址")
    void create_clearsPreviousDefault() {
        AddressBookDTO dto = dto();
        dto.setDefaultAddress(1);

        addressBookService.create(dto);

        String sql = capturedUpdateSql();
        assertTrue(sql.contains("user_id"), "取消默认只能作用于当前用户自己的地址");
        verify(addressBookMapper, times(1)).insert(any());
    }

    @Test
    @DisplayName("收货人为空时拒绝，且不落库")
    void create_rejectsBlankConsignee() {
        AddressBookDTO dto = dto();
        dto.setConsignee("  ");

        assertThrows(ParamException.class, () -> addressBookService.create(dto));
        verify(addressBookMapper, never()).insert(any());
    }

    @Test
    @DisplayName("手机号为空时拒绝")
    void create_rejectsBlankPhone() {
        AddressBookDTO dto = dto();
        dto.setPhone(null);

        assertThrows(ParamException.class, () -> addressBookService.create(dto));
        verify(addressBookMapper, never()).insert(any());
    }

    @Test
    @DisplayName("手机号格式非法时拒绝")
    void create_rejectsMalformedPhone() {
        AddressBookDTO dto = dto();
        dto.setPhone("1380013800");

        assertThrows(ParamException.class, () -> addressBookService.create(dto));
        verify(addressBookMapper, never()).insert(any());
    }

    @Test
    @DisplayName("所在地区为空时拒绝")
    void create_rejectsBlankRegion() {
        AddressBookDTO dto = dto();
        dto.setRegion("");

        assertThrows(ParamException.class, () -> addressBookService.create(dto));
        verify(addressBookMapper, never()).insert(any());
    }

    @Test
    @DisplayName("详细地址为空时拒绝")
    void create_rejectsBlankAddressDetail() {
        AddressBookDTO dto = dto();
        dto.setAddressDetail(null);

        assertThrows(ParamException.class, () -> addressBookService.create(dto));
        verify(addressBookMapper, never()).insert(any());
    }

    // ---------------- 列表 ----------------

    @Test
    @DisplayName("只查当前用户的地址，默认地址排在最前")
    void list_scopesToUserAndPutsDefaultFirst() {
        when(addressBookMapper.selectList(any())).thenReturn(Collections.emptyList());

        addressBookService.listByCurrentUser();

        String sql = capturedListSql();
        assertTrue(sql.contains("user_id"), "只能查自己的地址");
        assertTrue(sql.toLowerCase().contains("is_default"), "默认地址应排在最前");
    }

    @Test
    @DisplayName("没有地址时返回空列表而不是 null")
    void list_returnsEmptyListNotNull() {
        when(addressBookMapper.selectList(any())).thenReturn(Collections.emptyList());

        List<AddressBook> list = addressBookService.listByCurrentUser();

        assertNotNull(list, "空列表也不能返回 null，前端要能直接遍历");
        assertTrue(list.isEmpty());
    }

    // ---------------- 按 id 查询 ----------------

    @Test
    @DisplayName("查询自己的地址返回该地址")
    void getById_returnsOwnedAddress() {
        when(addressBookMapper.selectById(ADDRESS_ID)).thenReturn(address(CURRENT_USER, 0));

        assertEquals(ADDRESS_ID, addressBookService.getById(ADDRESS_ID).getId());
    }

    @Test
    @DisplayName("地址不存在返回 404 语义")
    void getById_rejectsMissing() {
        when(addressBookMapper.selectById(ADDRESS_ID)).thenReturn(null);

        assertThrows(NotFoundException.class, () -> addressBookService.getById(ADDRESS_ID));
    }

    @Test
    @DisplayName("不能读取他人的地址")
    void getById_rejectsOtherUsers() {
        when(addressBookMapper.selectById(ADDRESS_ID)).thenReturn(address(OTHER_USER, 0));

        assertThrows(ForbiddenException.class, () -> addressBookService.getById(ADDRESS_ID));
    }

    // ---------------- 修改 ----------------

    @Test
    @DisplayName("修改自己的地址")
    void update_appliesChanges() {
        when(addressBookMapper.selectById(ADDRESS_ID)).thenReturn(address(CURRENT_USER, 0));
        AddressBookDTO dto = dto();
        dto.setConsignee("李四");

        addressBookService.update(ADDRESS_ID, dto);

        ArgumentCaptor<AddressBook> captor = ArgumentCaptor.forClass(AddressBook.class);
        verify(addressBookMapper, times(1)).updateById(captor.capture());
        assertEquals("李四", captor.getValue().getConsignee());
    }

    @Test
    @DisplayName("不能修改他人的地址")
    void update_rejectsOtherUsers() {
        when(addressBookMapper.selectById(ADDRESS_ID)).thenReturn(address(OTHER_USER, 0));

        assertThrows(ForbiddenException.class, () -> addressBookService.update(ADDRESS_ID, dto()));
        verify(addressBookMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("修改不存在的地址返回 404 语义")
    void update_rejectsMissing() {
        when(addressBookMapper.selectById(ADDRESS_ID)).thenReturn(null);

        assertThrows(NotFoundException.class, () -> addressBookService.update(ADDRESS_ID, dto()));
        verify(addressBookMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("修改时手机号格式非法同样拒绝")
    void update_rejectsMalformedPhone() {
        when(addressBookMapper.selectById(ADDRESS_ID)).thenReturn(address(CURRENT_USER, 0));
        AddressBookDTO dto = dto();
        dto.setPhone("abc");

        assertThrows(ParamException.class, () -> addressBookService.update(ADDRESS_ID, dto));
        verify(addressBookMapper, never()).updateById(any());
    }

    // ---------------- 删除 ----------------

    @Test
    @DisplayName("删除自己的地址")
    void remove_deletesOwnedAddress() {
        when(addressBookMapper.selectById(ADDRESS_ID)).thenReturn(address(CURRENT_USER, 0));

        addressBookService.remove(ADDRESS_ID);

        verify(addressBookMapper, times(1)).deleteById(ADDRESS_ID);
    }

    @Test
    @DisplayName("不能删除他人的地址")
    void remove_rejectsOtherUsers() {
        when(addressBookMapper.selectById(ADDRESS_ID)).thenReturn(address(OTHER_USER, 0));

        assertThrows(ForbiddenException.class, () -> addressBookService.remove(ADDRESS_ID));
        verify(addressBookMapper, never()).deleteById(anyLong());
    }

    @Test
    @DisplayName("删除的是默认地址时，把剩余中最新的一条设为默认")
    void remove_promotesNewestWhenDefaultRemoved() {
        when(addressBookMapper.selectById(ADDRESS_ID)).thenReturn(address(CURRENT_USER, 1));
        AddressBook newer = address(CURRENT_USER, 0);
        newer.setId(31L);
        AddressBook older = address(CURRENT_USER, 0);
        older.setId(32L);
        when(addressBookMapper.selectList(any())).thenReturn(Arrays.asList(newer, older));

        addressBookService.remove(ADDRESS_ID);

        ArgumentCaptor<AddressBook> captor = ArgumentCaptor.forClass(AddressBook.class);
        verify(addressBookMapper, times(1)).updateById(captor.capture());
        assertEquals(31L, captor.getValue().getId(), "应当提升最新的那一条");
        assertEquals(1, captor.getValue().getDefaultAddress());
    }

    @Test
    @DisplayName("删除非默认地址时不改动其他地址")
    void remove_skipsPromotionWhenNotDefault() {
        when(addressBookMapper.selectById(ADDRESS_ID)).thenReturn(address(CURRENT_USER, 0));

        addressBookService.remove(ADDRESS_ID);

        verify(addressBookMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("删除最后一条默认地址时不报错")
    void remove_skipsPromotionWhenNoneLeft() {
        when(addressBookMapper.selectById(ADDRESS_ID)).thenReturn(address(CURRENT_USER, 1));
        when(addressBookMapper.selectList(any())).thenReturn(Collections.emptyList());

        addressBookService.remove(ADDRESS_ID);

        verify(addressBookMapper, times(1)).deleteById(ADDRESS_ID);
        verify(addressBookMapper, never()).updateById(any());
    }

    // ---------------- 设为默认 ----------------

    @Test
    @DisplayName("设为默认时先取消原有默认，再标记本条")
    void setDefault_clearsPreviousThenMarks() {
        when(addressBookMapper.selectById(ADDRESS_ID)).thenReturn(address(CURRENT_USER, 0));

        addressBookService.setDefault(ADDRESS_ID);

        assertTrue(capturedUpdateSql().contains("user_id"), "取消默认只能作用于当前用户自己的地址");
        ArgumentCaptor<AddressBook> captor = ArgumentCaptor.forClass(AddressBook.class);
        verify(addressBookMapper, times(1)).updateById(captor.capture());
        assertEquals(1, captor.getValue().getDefaultAddress());
    }

    @Test
    @DisplayName("不能把他人的地址设为默认")
    void setDefault_rejectsOtherUsers() {
        when(addressBookMapper.selectById(ADDRESS_ID)).thenReturn(address(OTHER_USER, 0));

        assertThrows(ForbiddenException.class, () -> addressBookService.setDefault(ADDRESS_ID));
        verify(addressBookMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("设置不存在的地址为默认返回 404 语义")
    void setDefault_rejectsMissing() {
        when(addressBookMapper.selectById(ADDRESS_ID)).thenReturn(null);

        assertThrows(NotFoundException.class, () -> addressBookService.setDefault(ADDRESS_ID));
        verify(addressBookMapper, never()).updateById(any());
    }

    // ---------------- 测试夹具 ----------------

    private AddressBookDTO dto() {
        AddressBookDTO dto = new AddressBookDTO();
        dto.setConsignee("张三");
        dto.setPhone("13800138000");
        dto.setRegion("浙江省杭州市西湖区");
        dto.setAddressDetail("文一西路 100 号");
        dto.setLabel("公司");
        return dto;
    }

    private AddressBook address(long userId, int isDefault) {
        AddressBook book = new AddressBook();
        book.setId(ADDRESS_ID);
        book.setUserId(userId);
        book.setConsignee("张三");
        book.setPhone("13800138000");
        book.setRegion("浙江省杭州市西湖区");
        book.setAddressDetail("文一西路 100 号");
        book.setDefaultAddress(isDefault);
        book.setCreatedAt(LocalDateTime.now());
        return book;
    }

    @SuppressWarnings("unchecked")
    private String capturedListSql() {
        ArgumentCaptor<LambdaQueryWrapper<AddressBook>> captor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(addressBookMapper).selectList(captor.capture());
        return captor.getValue().getTargetSql();
    }

    /** 抓「批量取消默认」那次 update(entity, wrapper) 的条件 */
    @SuppressWarnings("unchecked")
    private String capturedUpdateSql() {
        ArgumentCaptor<LambdaQueryWrapper<AddressBook>> captor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(addressBookMapper).update(any(), captor.capture());
        return captor.getValue().getTargetSql();
    }

    @Test
    @DisplayName("新增地址手机号格式不正确抛 ParamException")
    void create_invalidPhone_throwsParamException() {
        AddressBookDTO dto = new AddressBookDTO();
        dto.setConsignee("张三");
        dto.setPhone("abc");
        dto.setRegion("北京");
        dto.setAddressDetail("朝阳区");

        assertThrows(ParamException.class, () -> addressBookService.create(dto));
        verify(addressBookMapper, never()).insert(any());
    }

    @Test
    @DisplayName("新增地址手机号以 0 开头抛 ParamException")
    void create_phoneStartsWithZero_throwsParamException() {
        AddressBookDTO dto = new AddressBookDTO();
        dto.setConsignee("张三");
        dto.setPhone("01234567890");
        dto.setRegion("北京");
        dto.setAddressDetail("朝阳区");

        assertThrows(ParamException.class, () -> addressBookService.create(dto));
        verify(addressBookMapper, never()).insert(any());
    }

    @Test
    @DisplayName("新增地址手机号第二位为 2 抛 ParamException")
    void create_phoneSecondDigitTwo_throwsParamException() {
        AddressBookDTO dto = new AddressBookDTO();
        dto.setConsignee("张三");
        dto.setPhone("12345678901");
        dto.setRegion("北京");
        dto.setAddressDetail("朝阳区");

        assertThrows(ParamException.class, () -> addressBookService.create(dto));
        verify(addressBookMapper, never()).insert(any());
    }

    @Test
    @DisplayName("修改地址手机号格式不正确抛 ParamException")
    void update_invalidPhone_throwsParamException() {
        AddressBookDTO dto = new AddressBookDTO();
        dto.setConsignee("张三");
        dto.setPhone("abc");
        dto.setRegion("北京");
        dto.setAddressDetail("朝阳区");

        AddressBook address = new AddressBook();
        address.setId(1L);
        address.setUserId(1L);
        when(addressBookMapper.selectById(1L)).thenReturn(address);

        assertThrows(ParamException.class, () -> addressBookService.update(1L, dto));
        verify(addressBookMapper, never()).updateById(any());
    }
}
