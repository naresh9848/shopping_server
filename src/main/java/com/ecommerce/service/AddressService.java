package com.ecommerce.service;

import com.ecommerce.dto.address.AddressDtos.AddressRequest;
import com.ecommerce.dto.address.AddressDtos.AddressResponse;
import com.ecommerce.entity.Address;
import com.ecommerce.entity.User;
import com.ecommerce.exception.ApiException;
import com.ecommerce.mapper.UserMapper;
import com.ecommerce.repository.AddressRepository;
import com.ecommerce.repository.UserRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;

@ApplicationScoped
public class AddressService {

    @Inject
    AddressRepository addressRepository;

    @Inject
    UserRepository userRepository;

    @Transactional
    public List<AddressResponse> list(Long userId) {
        return addressRepository.findByUser(userId).stream().map(UserMapper::toAddressResponse).toList();
    }

    @Transactional
    public Address requireOwned(Long userId, Long addressId) {
        return addressRepository.findByIdAndUser(addressId, userId)
                .orElseThrow(() -> ApiException.notFound("ADDRESS_NOT_FOUND", "Delivery address not found"));
    }

    @Transactional
    public AddressResponse create(Long userId, AddressRequest request) {
        User user = userRepository.findActiveById(userId).orElseThrow(() -> ApiException.unauthorized("Authentication is required"));
        Address address = new Address();
        address.user = user;
        apply(address, request);
        boolean first = addressRepository.countByUser(userId) == 0;
        boolean makeDefault = first || Boolean.TRUE.equals(request.defaultAddress());
        if (makeDefault) {
            addressRepository.clearDefault(userId, null);
            address.isDefault = true;
        } else {
            address.isDefault = false;
        }
        addressRepository.persist(address);
        return UserMapper.toAddressResponse(address);
    }

    @Transactional
    public AddressResponse update(Long userId, Long addressId, AddressRequest request) {
        Address address = requireOwned(userId, addressId);
        apply(address, request);
        if (Boolean.TRUE.equals(request.defaultAddress())) {
            addressRepository.clearDefault(userId, address.id);
            address.isDefault = true;
        } else if (Boolean.FALSE.equals(request.defaultAddress()) && address.isDefault) {
            // Keep at least one default address: only unset when another address exists.
            if (addressRepository.countByUser(userId) > 1) {
                address.isDefault = false;
                Address other = addressRepository.findByUser(userId).stream().filter(a -> !a.id.equals(address.id)).findFirst().orElse(null);
                if (other != null) {
                    other.isDefault = true;
                }
            }
        }
        return UserMapper.toAddressResponse(address);
    }

    @Transactional
    public void delete(Long userId, Long addressId) {
        Address address = requireOwned(userId, addressId);
        boolean wasDefault = address.isDefault;
        addressRepository.delete(address);
        if (wasDefault) {
            addressRepository.findByUser(userId).stream().findFirst().ifPresent(next -> next.isDefault = true);
        }
    }

    @Transactional
    public AddressResponse setDefault(Long userId, Long addressId) {
        Address address = requireOwned(userId, addressId);
        addressRepository.clearDefault(userId, address.id);
        address.isDefault = true;
        return UserMapper.toAddressResponse(address);
    }

    private void apply(Address address, AddressRequest request) {
        address.label = request.label() == null || request.label().isBlank() ? "Home" : request.label().trim();
        address.fullName = request.fullName().trim();
        address.phone = request.phone().trim();
        address.line1 = request.line1().trim();
        address.line2 = request.line2() == null || request.line2().isBlank() ? null : request.line2().trim();
        address.city = request.city().trim();
        address.state = request.state().trim();
        address.postalCode = request.postalCode().trim();
        address.country = request.country() == null || request.country().isBlank() ? "India" : request.country().trim();
    }
}
