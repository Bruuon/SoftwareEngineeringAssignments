package elm.account.controller;

import elm.account.dto.AddressBookDTO;
import elm.account.service.AddressBookService;
import elm.account.vo.AddressBookVO;
import elm.common.Result;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 收货地址接口。
 *
 * <p>POST /api/v1/addresses 新增 GET /api/v1/addresses 我的地址列表（默认地址排最前） GET /api/v1/addresses/{id}
 * 单条详情 PATCH /api/v1/addresses/{id} 修改 DELETE /api/v1/addresses/{id} 删除 PUT
 * /api/v1/addresses/{id}/default 设为默认
 *
 * <p>「设为默认」用 PUT 到子资源：它是幂等的状态赋值，重复调用结果一致， 比在集合上加动词式 URI 更符合 §七 的资源命名要求。
 */
@RestController
@RequestMapping("/api/v1/addresses")
@RequiredArgsConstructor
public class AddressBookController {

    private final AddressBookService addressBookService;

    /** 新增地址。新建资源，返回 201 */
    @PostMapping
    public ResponseEntity<Result<AddressBookVO>> create(@RequestBody AddressBookDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Result.success(AddressBookVO.from(addressBookService.create(dto))));
    }

    /** 我的地址列表，默认地址排最前。没有地址时返回空数组而不是 null */
    @GetMapping
    public ResponseEntity<Result<List<AddressBookVO>>> list() {
        List<AddressBookVO> addresses =
                addressBookService.listByCurrentUser().stream().map(AddressBookVO::from).toList();
        return ResponseEntity.ok(Result.success(addresses));
    }

    /** 单条地址。不存在 404、非本人 403，均由 Service 抛出 */
    @GetMapping("/{id}")
    public ResponseEntity<Result<AddressBookVO>> get(@PathVariable("id") Long id) {
        return ResponseEntity.ok(
                Result.success(AddressBookVO.from(addressBookService.getById(id))));
    }

    /** 修改地址。局部更新用 PATCH */
    @PatchMapping("/{id}")
    public ResponseEntity<Result<Object>> update(
            @PathVariable("id") Long id, @RequestBody AddressBookDTO dto) {
        addressBookService.update(id, dto);
        return ResponseEntity.ok(Result.success(null, "修改成功"));
    }

    /** 删除地址。204 的语义是「没有内容」，不返回响应体 */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> remove(@PathVariable("id") Long id) {
        addressBookService.remove(id);
        return ResponseEntity.noContent().build();
    }

    /** 设为默认地址。幂等，重复调用结果一致，所以用 PUT */
    @PutMapping("/{id}/default")
    public ResponseEntity<Result<Object>> setDefault(@PathVariable("id") Long id) {
        addressBookService.setDefault(id);
        return ResponseEntity.ok(Result.success(null, "设置成功"));
    }
}
