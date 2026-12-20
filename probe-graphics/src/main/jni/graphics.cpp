#define VK_USE_PLATFORM_ANDROID_KHR
#include <vulkan/vulkan.h>
#include <android/native_window_jni.h>
#include <vector>

#define CHECK_VK(expr) do { VkResult r = (expr); if (r != VK_SUCCESS) return r; } while (false)

struct Renderer {
    VkInstance instance{};
    VkSurfaceKHR surface{};
    VkDevice device{};
    VkQueue queue{};
    VkSwapchainKHR swap{};
    std::vector<VkImage> images;
    VkCommandPool pool{};
    VkCommandBuffer cmd{};
    VkFence acquired{};

    ~Renderer() {
        if (device) {
            vkDeviceWaitIdle(device);
            vkDestroyFence(device, acquired, nullptr);
            vkDestroyCommandPool(device, pool, nullptr);
            vkDestroySwapchainKHR(device, swap, nullptr);
            vkDestroyDevice(device, nullptr);
        }
        if (surface) vkDestroySurfaceKHR(instance, surface, nullptr);
        if (instance) vkDestroyInstance(instance, nullptr);
    }

    VkResult init(ANativeWindow* window) {
        const char* extensions[] = {VK_KHR_SURFACE_EXTENSION_NAME, VK_KHR_ANDROID_SURFACE_EXTENSION_NAME};
        VkInstanceCreateInfo ic{VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO};
        ic.enabledExtensionCount = 2;
        ic.ppEnabledExtensionNames = extensions;
        CHECK_VK(vkCreateInstance(&ic, nullptr, &instance));
        VkAndroidSurfaceCreateInfoKHR sc{VK_STRUCTURE_TYPE_ANDROID_SURFACE_CREATE_INFO_KHR};
        sc.window = window;
        CHECK_VK(vkCreateAndroidSurfaceKHR(instance, &sc, nullptr, &surface));
        uint32_t count = 0;
        CHECK_VK(vkEnumeratePhysicalDevices(instance, &count, nullptr));
        if (!count) return VK_ERROR_INITIALIZATION_FAILED;
        std::vector<VkPhysicalDevice> devices(count);
        CHECK_VK(vkEnumeratePhysicalDevices(instance, &count, devices.data()));
        VkPhysicalDevice gpu = devices.front();
        vkGetPhysicalDeviceQueueFamilyProperties(gpu, &count, nullptr);
        std::vector<VkQueueFamilyProperties> families(count);
        vkGetPhysicalDeviceQueueFamilyProperties(gpu, &count, families.data());
        uint32_t family = 0;
        for (; family < count; ++family) {
            VkBool32 present;
            CHECK_VK(vkGetPhysicalDeviceSurfaceSupportKHR(gpu, family, surface, &present));
            if (present && (families[family].queueFlags & VK_QUEUE_GRAPHICS_BIT)) break;
        }
        if (family == count) return VK_ERROR_INITIALIZATION_FAILED;
        float priority = 1;
        VkDeviceQueueCreateInfo qc{VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO};
        qc.queueFamilyIndex = family;
        qc.queueCount = 1;
        qc.pQueuePriorities = &priority;
        const char* ext = VK_KHR_SWAPCHAIN_EXTENSION_NAME;
        VkDeviceCreateInfo dc{VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO};
        dc.queueCreateInfoCount = 1;
        dc.pQueueCreateInfos = &qc;
        dc.enabledExtensionCount = 1;
        dc.ppEnabledExtensionNames = &ext;
        CHECK_VK(vkCreateDevice(gpu, &dc, nullptr, &device));
        vkGetDeviceQueue(device, family, 0, &queue);

        VkSurfaceCapabilitiesKHR caps;
        CHECK_VK(vkGetPhysicalDeviceSurfaceCapabilitiesKHR(gpu, surface, &caps));
        CHECK_VK(vkGetPhysicalDeviceSurfaceFormatsKHR(gpu, surface, &count, nullptr));
        if (!count || !(caps.supportedUsageFlags & VK_IMAGE_USAGE_TRANSFER_DST_BIT))
            return VK_ERROR_FORMAT_NOT_SUPPORTED;
        std::vector<VkSurfaceFormatKHR> formats(count);
        CHECK_VK(vkGetPhysicalDeviceSurfaceFormatsKHR(gpu, surface, &count, formats.data()));
        VkSwapchainCreateInfoKHR sw{VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR};
        sw.surface = surface;
        sw.minImageCount = caps.minImageCount;
        sw.imageFormat = formats.front().format;
        sw.imageColorSpace = formats.front().colorSpace;
        sw.imageExtent = caps.currentExtent;
        sw.imageArrayLayers = 1;
        sw.imageUsage = VK_IMAGE_USAGE_TRANSFER_DST_BIT;
        sw.preTransform = caps.currentTransform;
        sw.compositeAlpha = VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR;
        sw.presentMode = VK_PRESENT_MODE_FIFO_KHR;
        CHECK_VK(vkCreateSwapchainKHR(device, &sw, nullptr, &swap));
        CHECK_VK(vkGetSwapchainImagesKHR(device, swap, &count, nullptr));
        images.resize(count);
        CHECK_VK(vkGetSwapchainImagesKHR(device, swap, &count, images.data()));
        VkCommandPoolCreateInfo pc{VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO};
        pc.queueFamilyIndex = family;
        CHECK_VK(vkCreateCommandPool(device, &pc, nullptr, &pool));
        VkCommandBufferAllocateInfo alloc{VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO};
        alloc.commandPool = pool;
        alloc.commandBufferCount = 1;
        CHECK_VK(vkAllocateCommandBuffers(device, &alloc, &cmd));
        VkFenceCreateInfo fc{VK_STRUCTURE_TYPE_FENCE_CREATE_INFO};
        return vkCreateFence(device, &fc, nullptr, &acquired);
    }

    // One frame per touch or surface recreation. No continuous render loop.
    VkResult draw(int color) {
        uint32_t index;
        const uint64_t timeout = 1000000000;
        CHECK_VK(vkResetFences(device, 1, &acquired));
        VkResult acquire = vkAcquireNextImageKHR(device, swap, timeout, VK_NULL_HANDLE, acquired, &index);
        if (acquire != VK_SUCCESS && acquire != VK_SUBOPTIMAL_KHR) return acquire;
        CHECK_VK(vkWaitForFences(device, 1, &acquired, VK_TRUE, timeout));
        CHECK_VK(vkResetCommandPool(device, pool, 0));
        VkCommandBufferBeginInfo begin{VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};
        CHECK_VK(vkBeginCommandBuffer(cmd, &begin));
        VkImageMemoryBarrier barrier{VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
        barrier.image = images[index];
        barrier.srcQueueFamilyIndex = barrier.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        barrier.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
        barrier.newLayout = VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;
        barrier.dstAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
        vkCmdPipelineBarrier(cmd, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT,
                             0, 0, nullptr, 0, nullptr, 1, &barrier);
        const VkClearColorValue palette[] = {{{0.06f, 0.16f, 0.38f, 1}}, {{0.02f, 0.35f, 0.32f, 1}},
                                             {{0.36f, 0.13f, 0.35f, 1}}};
        vkCmdClearColorImage(cmd, barrier.image, barrier.newLayout, &palette[color % 3],
                             1, &barrier.subresourceRange);
        barrier.oldLayout = barrier.newLayout;
        barrier.newLayout = VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;
        barrier.srcAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
        barrier.dstAccessMask = 0;
        vkCmdPipelineBarrier(cmd, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT,
                             0, 0, nullptr, 0, nullptr, 1, &barrier);
        CHECK_VK(vkEndCommandBuffer(cmd));
        VkSubmitInfo submit{VK_STRUCTURE_TYPE_SUBMIT_INFO};
        submit.commandBufferCount = 1;
        submit.pCommandBuffers = &cmd;
        CHECK_VK(vkQueueSubmit(queue, 1, &submit, VK_NULL_HANDLE));
        CHECK_VK(vkQueueWaitIdle(queue));
        VkPresentInfoKHR info{VK_STRUCTURE_TYPE_PRESENT_INFO_KHR};
        info.swapchainCount = 1;
        info.pSwapchains = &swap;
        info.pImageIndices = &index;
        return vkQueuePresentKHR(queue, &info);
    }
};

extern "C" JNIEXPORT jlong JNICALL
Java_org_litespace_probe_graphics_MainActivity_create(JNIEnv* env, jclass, jobject surface) {
    ANativeWindow* window = ANativeWindow_fromSurface(env, surface);
    if (!window) return 0;
    auto* renderer = new Renderer();
    VkResult status = renderer->init(window);
    ANativeWindow_release(window);
    if (status == VK_SUCCESS) return reinterpret_cast<jlong>(renderer);
    delete renderer;
    return 0;
}

extern "C" JNIEXPORT jint JNICALL
Java_org_litespace_probe_graphics_MainActivity_draw(JNIEnv*, jclass, jlong handle, jint color) {
    return reinterpret_cast<Renderer*>(handle)->draw(color);
}

extern "C" JNIEXPORT void JNICALL
Java_org_litespace_probe_graphics_MainActivity_destroy(JNIEnv*, jclass, jlong handle) {
    delete reinterpret_cast<Renderer*>(handle);
}
