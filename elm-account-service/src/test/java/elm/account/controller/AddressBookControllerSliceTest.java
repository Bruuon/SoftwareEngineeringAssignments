package elm.account.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;

import elm.account.dto.AddressBookDTO;
import elm.account.entity.AddressBook;
import elm.account.service.AddressBookService;
import elm.common.GlobalExceptionHandler;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Arrays;
import java.util.Collections;

/**
 * 收货地址接口切片测试。只加载 Web 层，AddressBookService 被 @MockBean 隔离。 业务分支已在 AddressBookServiceImplTest
 * 覆盖，这里只断言 HTTP 契约。
 */
@Import(GlobalExceptionHandler.class)
@WebMvcTest(AddressBookController.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("收货地址接口 AddressBookController")
class AddressBookControllerSliceTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @MockBean private AddressBookService addressBookService;

    // ---------------- 新增 ----------------

    @Test
    @DisplayName("新增地址返回 201 与地址信息")
    void create_returns201() throws Exception {
        when(addressBookService.create(any(AddressBookDTO.class))).thenReturn(address(30L, 0));

        mockMvc.perform(
                        post("/api/v1/addresses")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data.consignee").value("张三"))
                .andExpect(jsonPath("$.data.phone").value("13800138000"));
    }

    @Test
    @DisplayName("收货人为空返回 400")
    void create_returns400WhenConsigneeBlank() throws Exception {
        when(addressBookService.create(any(AddressBookDTO.class)))
                .thenThrow(new ParamException("收货人不能为空"));

        mockMvc.perform(
                        post("/api/v1/addresses")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(0));
    }

    @Test
    @DisplayName("手机号格式非法返回 400")
    void create_returns400WhenPhoneMalformed() throws Exception {
        when(addressBookService.create(any(AddressBookDTO.class)))
                .thenThrow(new ParamException("手机号格式不正确"));

        mockMvc.perform(
                        post("/api/v1/addresses")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto())))
                .andExpect(status().isBadRequest());
    }

    // ---------------- 列表 ----------------

    @Test
    @DisplayName("地址列表返回 200 与数组")
    void list_returns200WithArray() throws Exception {
        when(addressBookService.listByCurrentUser())
                .thenReturn(Arrays.asList(address(30L, 1), address(31L, 0)));

        mockMvc.perform(get("/api/v1/addresses"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].isDefault").value(1));
    }

    @Test
    @DisplayName("没有地址时 data 是空数组而不是 null")
    void list_returnsEmptyArrayNotNull() throws Exception {
        when(addressBookService.listByCurrentUser()).thenReturn(Collections.emptyList());

        mockMvc.perform(get("/api/v1/addresses"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    @DisplayName("用 PUT 调用集合 URI 返回 405")
    void list_returns405OnPut() throws Exception {
        mockMvc.perform(put("/api/v1/addresses")).andExpect(status().isMethodNotAllowed());
    }

    // ---------------- 单条查询 ----------------

    @Test
    @DisplayName("查询单条地址返回 200")
    void get_returns200() throws Exception {
        when(addressBookService.getById(anyLong())).thenReturn(address(30L, 0));

        mockMvc.perform(get("/api/v1/addresses/30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(30));

        verify(addressBookService).getById(30L);
    }

    @Test
    @DisplayName("地址不存在返回 404")
    void get_returns404WhenMissing() throws Exception {
        when(addressBookService.getById(anyLong())).thenThrow(new NotFoundException("收货地址不存在"));

        mockMvc.perform(get("/api/v1/addresses/30")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("读取他人地址返回 403")
    void get_returns403WhenOtherUser() throws Exception {
        when(addressBookService.getById(anyLong()))
                .thenThrow(new ForbiddenException("无权操作他人的收货地址"));

        mockMvc.perform(get("/api/v1/addresses/30")).andExpect(status().isForbidden());
    }

    // ---------------- 修改 ----------------

    @Test
    @DisplayName("修改地址返回 200，并把 id 与请求体透传给 Service")
    void update_returns200() throws Exception {
        doNothing().when(addressBookService).update(anyLong(), any(AddressBookDTO.class));

        mockMvc.perform(
                        patch("/api/v1/addresses/30")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1));

        verify(addressBookService).update(anyLong(), any(AddressBookDTO.class));
    }

    @Test
    @DisplayName("修改他人地址返回 403")
    void update_returns403WhenOtherUser() throws Exception {
        doThrow(new ForbiddenException("无权操作他人的收货地址"))
                .when(addressBookService)
                .update(anyLong(), any(AddressBookDTO.class));

        mockMvc.perform(
                        patch("/api/v1/addresses/30")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(dto())))
                .andExpect(status().isForbidden());
    }

    // ---------------- 删除 ----------------

    @Test
    @DisplayName("删除地址返回 204 且响应体为空")
    void remove_returns204() throws Exception {
        doNothing().when(addressBookService).remove(anyLong());

        mockMvc.perform(delete("/api/v1/addresses/30"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(addressBookService).remove(30L);
    }

    @Test
    @DisplayName("删除不存在的地址返回 404")
    void remove_returns404WhenMissing() throws Exception {
        doThrow(new NotFoundException("收货地址不存在")).when(addressBookService).remove(anyLong());

        mockMvc.perform(delete("/api/v1/addresses/30")).andExpect(status().isNotFound());
    }

    // ---------------- 设为默认 ----------------

    @Test
    @DisplayName("设为默认返回 200")
    void setDefault_returns200() throws Exception {
        doNothing().when(addressBookService).setDefault(anyLong());

        mockMvc.perform(put("/api/v1/addresses/30/default"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1));

        verify(addressBookService).setDefault(30L);
    }

    @Test
    @DisplayName("把他人地址设为默认返回 403")
    void setDefault_returns403WhenOtherUser() throws Exception {
        doThrow(new ForbiddenException("无权操作他人的收货地址"))
                .when(addressBookService)
                .setDefault(anyLong());

        mockMvc.perform(put("/api/v1/addresses/30/default")).andExpect(status().isForbidden());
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

    private AddressBook address(long id, int isDefault) {
        AddressBook book = new AddressBook();
        book.setId(id);
        book.setUserId(1L);
        book.setConsignee("张三");
        book.setPhone("13800138000");
        book.setRegion("浙江省杭州市西湖区");
        book.setAddressDetail("文一西路 100 号");
        book.setDefaultAddress(isDefault);
        return book;
    }
}
