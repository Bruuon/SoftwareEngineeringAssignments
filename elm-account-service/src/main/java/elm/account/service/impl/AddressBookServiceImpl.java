package elm.account.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import elm.account.dto.AddressBookDTO;
import elm.account.entity.AddressBook;
import elm.account.mapper.AddressBookMapper;
import elm.account.service.AddressBookService;
import elm.common.UserContext;
import elm.common.exception.ForbiddenException;
import elm.common.exception.NotFoundException;
import elm.common.exception.ParamException;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * 收货地址服务实现。
 *
 * <p>两条不变量： 一、每个用户至多一条默认地址——凡是会产生默认地址的路径（新增默认、设为默认、 删除默认后自动提升）都要先把旧的清掉； 二、所有按 id 的操作都先过属主校验。reggie
 * 原版的 AddressBookController 任何登录用户都能读写任意地址 id，是实打实的越权漏洞。
 */
@Service
@RequiredArgsConstructor
public class AddressBookServiceImpl implements AddressBookService {

    /** 中国大陆手机号：1 开头共 11 位 */
    private static final Pattern PHONE = Pattern.compile("^1[3-9]\\d{9}$");

    private static final int DEFAULT_YES = 1;
    private static final int DEFAULT_NO = 0;

    private final AddressBookMapper addressBookMapper;

    @Override
    @Transactional
    public AddressBook create(AddressBookDTO dto) {
        validate(dto);

        boolean asDefault = Integer.valueOf(DEFAULT_YES).equals(dto.getDefaultAddress());
        if (asDefault) {
            clearCurrentDefault();
        }

        AddressBook address = new AddressBook();
        // 归属取自登录态，请求体里传了 userId 也不作数
        address.setUserId(UserContext.getCurrentId());
        address.setConsignee(dto.getConsignee().trim());
        address.setPhone(dto.getPhone().trim());
        address.setRegion(dto.getRegion().trim());
        address.setAddressDetail(dto.getAddressDetail().trim());
        address.setLabel(dto.getLabel());
        // DB 的 chk_address_books_is_default 不接受 null
        address.setDefaultAddress(asDefault ? DEFAULT_YES : DEFAULT_NO);

        addressBookMapper.insert(address);
        return address;
    }

    @Override
    public List<AddressBook> listByCurrentUser() {
        List<AddressBook> list =
                addressBookMapper.selectList(
                        new LambdaQueryWrapper<AddressBook>()
                                .eq(AddressBook::getUserId, UserContext.getCurrentId())
                                .orderByDesc(AddressBook::getDefaultAddress)
                                .orderByDesc(AddressBook::getCreatedAt));
        return list == null ? Collections.emptyList() : list;
    }

    @Override
    public AddressBook getById(Long id) {
        return requireOwned(id);
    }

    @Override
    public void update(Long id, AddressBookDTO dto) {
        AddressBook address = requireOwned(id);
        validate(dto);

        address.setConsignee(dto.getConsignee().trim());
        address.setPhone(dto.getPhone().trim());
        address.setRegion(dto.getRegion().trim());
        address.setAddressDetail(dto.getAddressDetail().trim());
        address.setLabel(dto.getLabel());

        addressBookMapper.updateById(address);
    }

    /** 删除地址。删掉的若是默认地址，把剩余中最新的一条提升为默认， 避免用户下次下单时没有可选中的默认地址（elm.tex UC-3.3）。 */
    @Override
    @Transactional
    public void remove(Long id) {
        AddressBook address = requireOwned(id);
        addressBookMapper.deleteById(id);

        if (!Integer.valueOf(DEFAULT_YES).equals(address.getDefaultAddress())) {
            return;
        }
        List<AddressBook> remaining =
                addressBookMapper.selectList(
                        new LambdaQueryWrapper<AddressBook>()
                                .eq(AddressBook::getUserId, UserContext.getCurrentId())
                                .orderByDesc(AddressBook::getCreatedAt));
        if (remaining == null || remaining.isEmpty()) {
            return;
        }
        AddressBook newest = remaining.get(0);
        newest.setDefaultAddress(DEFAULT_YES);
        addressBookMapper.updateById(newest);
    }

    @Override
    @Transactional
    public void setDefault(Long id) {
        AddressBook address = requireOwned(id);
        clearCurrentDefault();
        address.setDefaultAddress(DEFAULT_YES);
        addressBookMapper.updateById(address);
    }

    // ---------------- 内部 ----------------

    /** 把当前用户已有的默认地址全部置为非默认，保证「至多一条默认」这条不变量 */
    private void clearCurrentDefault() {
        AddressBook reset = new AddressBook();
        reset.setDefaultAddress(DEFAULT_NO);
        addressBookMapper.update(
                reset,
                new LambdaQueryWrapper<AddressBook>()
                        .eq(AddressBook::getUserId, UserContext.getCurrentId())
                        .eq(AddressBook::getDefaultAddress, DEFAULT_YES));
    }

    /** 取出地址并校验属主，不存在 404、非本人 403 */
    private AddressBook requireOwned(Long id) {
        AddressBook address = addressBookMapper.selectById(id);
        if (address == null) {
            throw new NotFoundException("收货地址不存在");
        }
        if (!Objects.equals(address.getUserId(), UserContext.getCurrentId())) {
            throw new ForbiddenException("无权操作他人的收货地址");
        }
        return address;
    }

    /** 四个字段在 DB 里都是 NOT NULL，空值必须在这里就拦掉 */
    private void validate(AddressBookDTO dto) {
        requireText(dto.getConsignee(), "收货人不能为空");
        requireText(dto.getPhone(), "手机号不能为空");
        if (!PHONE.matcher(dto.getPhone().trim()).matches()) {
            throw new ParamException("手机号格式不正确");
        }
        requireText(dto.getRegion(), "所在地区不能为空");
        requireText(dto.getAddressDetail(), "详细地址不能为空");
    }

    private void requireText(String value, String message) {
        if (value == null || value.trim().isEmpty()) {
            throw new ParamException(message);
        }
    }
}
