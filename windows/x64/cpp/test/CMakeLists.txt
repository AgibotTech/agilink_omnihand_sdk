# Copyright (c) 2025, Agibot Co., Ltd.
# AGILINK OmniHand SDK is licensed under Mulan PSL v2

cmake_minimum_required(VERSION 3.22)
project(omnihand_tests LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Option to enable/disable tests
option(BUILD_CPP_TESTS "Build C++ unit tests" ON)
option(OMNIHAND_BUILD_INTERNAL_TESTS "Build internal maintenance and protocol tests" OFF)
option(BUILD_OMNIHAND_3_LITE "Build OmniHand 3 Lite tests" ON)
option(BUILD_OMNIHAND_3_ULTRA_M "Build OmniHand 3 Ultra M tests" ON)
option(BUILD_OMNI_PICKER_3 "Build OmniPicker 3 tests" ON)

if(NOT BUILD_CPP_TESTS)
  return()
endif()

if(OMNIHAND_BUILD_INTERNAL_TESTS)
  add_compile_definitions(OMNIHAND_BUILD_INTERNAL_TESTS)
  include_directories("${CMAKE_CURRENT_SOURCE_DIR}/../src/internal")
endif()

# GoogleTest: prefer cpp/third_party/googletest-1.14.0 in repo and use add_subdirectory directly,
# to avoid FetchContent generating googletest-subbuild; after project path migration, absolute paths in _deps CMakeCache may mismatch and fail.
get_filename_component(_gtest_vendor_default "${CMAKE_CURRENT_LIST_DIR}/../third_party/googletest-1.14.0" ABSOLUTE)
if(NOT googletest_LOCAL_SOURCE AND EXISTS "${_gtest_vendor_default}/CMakeLists.txt")
  set(googletest_LOCAL_SOURCE "${_gtest_vendor_default}" CACHE PATH "Local googletest source (skips FetchContent)")
endif()

include(FetchContent)
# For Windows: Prevent overriding the parent project's compiler settings
set(gtest_force_shared_crt ON CACHE BOOL "" FORCE)

if(googletest_LOCAL_SOURCE)
  get_filename_component(_gtest_src "${googletest_LOCAL_SOURCE}" ABSOLUTE)
  add_subdirectory("${_gtest_src}" "${CMAKE_BINARY_DIR}/_deps/googletest-build" EXCLUDE_FROM_ALL)
else()
  FetchContent_Declare(
    googletest
    GIT_REPOSITORY https://github.com/google/googletest.git
    GIT_TAG        v1.14.0
  )
  FetchContent_MakeAvailable(googletest)
endif()

# Enable testing
enable_testing()

if(OMNIHAND_BUILD_INTERNAL_TESTS AND TARGET omnihand)
  # Compile the real transport against a link-time PCAN substitute. This target
  # never links PCANBasic or accesses hardware.
  add_executable(test_pcan_device
    test_pcan_device.cc
    ../src/can/pcan_device.cc
    ../src/can/can_bus_device.cc
    ../src/omnihand/device_context.cc
    ../src/utils/receive_timestamp.cc)
  target_compile_definitions(test_pcan_device PRIVATE BUILDING_DLL)
  target_include_directories(test_pcan_device PRIVATE
    ../src "${PCAN_DIR}")
  target_link_libraries(test_pcan_device PRIVATE GTest::gtest_main agilink_logger)
  add_test(NAME PcanDeviceTest COMMAND test_pcan_device)
endif()

# Support both: building together (as subdirectory) and building separately (after installation)
if(TARGET omnihand)
  set(OMNIHAND_TARGET omnihand)
else()
  # Building separately: find installed omnihand package
  if(NOT CMAKE_PREFIX_PATH AND DEFINED ENV{CMAKE_PREFIX_PATH})
    if(WIN32)
      set(CMAKE_PREFIX_PATH "$ENV{CMAKE_PREFIX_PATH}")
    else()
      string(REPLACE ":" ";" CMAKE_PREFIX_PATH "$ENV{CMAKE_PREFIX_PATH}")
    endif()
  endif()
  if(NOT CMAKE_PREFIX_PATH)
    list(APPEND CMAKE_PREFIX_PATH "/usr/local")
  endif()
  foreach(_prefix ${CMAKE_PREFIX_PATH})
    list(APPEND CMAKE_MODULE_PATH "${_prefix}/share/cmake/omnihand")
  endforeach()
  find_package(omnihand REQUIRED)
  set(OMNIHAND_TARGET omnihand)
endif()

# Always use the top-level binary directory to ensure consistent output location
get_filename_component(TOP_LEVEL_BINARY_DIR "${CMAKE_BINARY_DIR}" DIRECTORY)
if(CMAKE_SOURCE_DIR STREQUAL CMAKE_CURRENT_SOURCE_DIR)
  # Standalone build - use current binary dir
  set(TEST_OUTPUT_DIR "${CMAKE_BINARY_DIR}/bin/omnihand/test")
else()
  # Subdirectory build - use top-level binary dir (parent of cpp/test build dir)
  # CMAKE_BINARY_DIR is the top-level build directory when building as subdirectory
  set(TEST_OUTPUT_DIR "${CMAKE_BINARY_DIR}/bin/omnihand/test")
endif()

# OmniHand 2025 (O10) Tests - Combined USB/CANFD (legacy)
add_executable(test_omnihand_2025 test_omnihand_2025.cc)
target_link_libraries(
  test_omnihand_2025
  PRIVATE
  ${OMNIHAND_TARGET}
  GTest::gtest
)
set_target_properties(test_omnihand_2025 PROPERTIES
  RUNTIME_OUTPUT_DIRECTORY "${TEST_OUTPUT_DIR}"
)
add_test(NAME OmniHand2025Test COMMAND test_omnihand_2025)

# OmniHand Pro 2025 (O12) Tests
add_executable(test_omnihand_pro_2025 test_omnihand_pro_2025.cc)
target_link_libraries(
  test_omnihand_pro_2025
  PRIVATE
  ${OMNIHAND_TARGET}
  GTest::gtest
)
set_target_properties(test_omnihand_pro_2025 PROPERTIES
  RUNTIME_OUTPUT_DIRECTORY "${TEST_OUTPUT_DIR}"
)
add_test(NAME OmniHandPro2025Test COMMAND test_omnihand_pro_2025)

# OmniHand 3 Lite (O4) Tests (conditionally)
# Note: BUILD_OMNIHAND_3_LITE is defined in the main CMakeLists.txt
if(BUILD_OMNIHAND_3_LITE)
  add_executable(test_omnihand_3_lite test_omnihand_3_lite.cc)
  target_compile_definitions(test_omnihand_3_lite PRIVATE BUILD_OMNIHAND_3_LITE)
  target_link_libraries(
    test_omnihand_3_lite
    PRIVATE
    ${OMNIHAND_TARGET}
    GTest::gtest
  )
  set_target_properties(test_omnihand_3_lite PROPERTIES
    RUNTIME_OUTPUT_DIRECTORY "${TEST_OUTPUT_DIR}"
  )
  add_test(NAME OmniHand3LiteTest COMMAND test_omnihand_3_lite)
endif()

# OmniHand 3 Ultra M T1.3/T1.5 Tests
if(BUILD_OMNIHAND_3_ULTRA_M)
  add_executable(test_omnihand_3_ultra_m test_omnihand_3_ultra_m.cc)
  target_link_libraries(
    test_omnihand_3_ultra_m
    PRIVATE
    ${OMNIHAND_TARGET}
    GTest::gtest
  )
  set_target_properties(test_omnihand_3_ultra_m PROPERTIES
    RUNTIME_OUTPUT_DIRECTORY "${TEST_OUTPUT_DIR}"
  )
  add_test(NAME OmniHand3UltraMTest COMMAND test_omnihand_3_ultra_m)
endif()

# OmniPicker 3 (OP3) Tests
# Note: BUILD_OMNI_PICKER_3 is defined in the main CMakeLists.txt
# Defaults to ZLG CANFD; select RS485 explicitly with -d rs485 -p PORT.
if(BUILD_OMNI_PICKER_3)
  add_executable(test_omnipicker_3 test_omnipicker_3.cc)
  target_link_libraries(
    test_omnipicker_3
    PRIVATE
    ${OMNIHAND_TARGET}
    GTest::gtest
  )
  set_target_properties(test_omnipicker_3 PROPERTIES
    RUNTIME_OUTPUT_DIRECTORY "${TEST_OUTPUT_DIR}"
  )
  add_test(NAME OmniPicker3Test COMMAND test_omnipicker_3)
endif()
