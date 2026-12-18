// language: Objective-C++, file: HydrogenMenu.mm, target: iOS 14+ arm64 (dylib injected into Free Fire IPA)
#import <UIKit/UIKit.h>
#import <QuartzCore/QuartzCore.h>
#import <mach/mach.h>
#import <mach-o/dyld.h>
#import <objc/runtime.h>
#import <sys/sysctl.h>
#import <unistd.h>
#import <cmath>
#import <cstdint>
#import <cstring>

namespace ios_sec {
    inline bool isDebuggerAttached() {
        int mib[4] = {CTL_KERN, KERN_PROC, KERN_PROC_PID, getpid()};
        struct kinfo_proc info{};
        size_t size = sizeof(info);
        sysctl(mib, 4, &info, &size, nullptr, 0);
        return (info.kp_proc.p_flag & P_TRACED) != 0;
    }

    inline intptr_t getUnitySlide(uintptr_t* outBase) {
        uint32_t count = _dyld_image_count();
        for (uint32_t i = 0; i < count; ++i) {
            const char* name = _dyld_get_image_name(i);
            if (name && strstr(name, "UnityFramework")) {
                if (outBase) *outBase = reinterpret_cast<uintptr_t>(_dyld_get_image_header(i));
                return _dyld_get_image_vmaddr_slide(i);
            }
        }
        if (outBase) *outBase = reinterpret_cast<uintptr_t>(_dyld_get_image_header(0));
        return _dyld_get_image_vmaddr_slide(0);
    }

    // Jailed-safe __DATA vtable / pointer swap (does not violate W^X on code pages)
    inline uintptr_t swapVtableEntry(void** vtable, size_t index, uintptr_t detour) {
        if (!vtable) return 0;
        uintptr_t orig = reinterpret_cast<uintptr_t>(vtable[index]);
        vtable[index] = reinterpret_cast<void*>(detour);
        return orig;
    }
}

@interface HydrogenPassthroughWindow : UIWindow
@property (nonatomic, weak) UIView* bubbleRef;
@property (nonatomic, weak) UIView* panelRef;
@end

@implementation HydrogenPassthroughWindow
- (UIView*)hitTest:(CGPoint)point withEvent:(UIEvent*)event {
    if (self.panelRef && !self.panelRef.hidden && CGRectContainsPoint(self.panelRef.frame, point)) {
        return [super hitTest:point withEvent:event];
    }
    if (self.bubbleRef && !self.bubbleRef.hidden && CGRectContainsPoint(self.bubbleRef.frame, point)) {
        return [super hitTest:point withEvent:event];
    }
    return nil; // Pass all touches through to the game
}
@end

@interface HydrogenOverlayController : NSObject
@property (nonatomic, strong) HydrogenPassthroughWindow* overlayWindow;
@property (nonatomic, strong) UIView* menuPanel;
@property (nonatomic, strong) UIButton* bubbleBtn;
@property (nonatomic, strong) CAShapeLayer* fovLayer;
@property (nonatomic, strong) CAShapeLayer* crosshairLayer;
@property (nonatomic, assign) BOOL aimbotOn;
@property (nonatomic, assign) BOOL espOn;
@property (nonatomic, assign) BOOL fovOn;
@property (nonatomic, assign) BOOL crosshairOn;
@property (nonatomic, assign) CGFloat fovRadius;
+ (instancetype)shared;
- (void)show;
@end

@implementation HydrogenOverlayController

+ (instancetype)shared {
    static HydrogenOverlayController* inst = nil;
    static dispatch_once_t onceToken;
    dispatch_once(&onceToken, ^{ inst = [[HydrogenOverlayController alloc] init]; });
    return inst;
}

- (void)show {
    if (ios_sec::isDebuggerAttached()) return;
    self.fovRadius = 90.0;
    self.fovOn = YES;
    self.crosshairOn = YES;

    dispatch_async(dispatch_get_main_queue(), ^{
        CGRect bounds = [UIScreen mainScreen].bounds;
        self.overlayWindow = [[HydrogenPassthroughWindow alloc] initWithFrame:bounds];
        self.overlayWindow.windowLevel = UIWindowLevelAlert + 200;
        self.overlayWindow.backgroundColor = [UIColor clearColor];
        self.overlayWindow.hidden = NO;

        [self setupEspLayers:bounds];
        [self setupBubble];
        [self setupMenuPanel:bounds];

        self.overlayWindow.bubbleRef = self.bubbleBtn;
        self.overlayWindow.panelRef = self.menuPanel;
    });
}

- (void)setupEspLayers:(CGRect)bounds {
    CGPoint c = CGPointMake(CGRectGetMidX(bounds), CGRectGetMidY(bounds));

    self.fovLayer = [CAShapeLayer layer];
    self.fovLayer.strokeColor = [UIColor colorWithRed:0 green:0.94 blue:1 alpha:0.85].CGColor;
    self.fovLayer.fillColor = [UIColor clearColor].CGColor;
    self.fovLayer.lineWidth = 1.8;
    self.fovLayer.path = [UIBezierPath bezierPathWithArcCenter:c radius:self.fovRadius startAngle:0 endAngle:6.283185307179586 clockwise:YES].CGPath;
    [self.overlayWindow.layer addSublayer:self.fovLayer];

    self.crosshairLayer = [CAShapeLayer layer];
    self.crosshairLayer.strokeColor = [UIColor colorWithRed:0 green:1 blue:0.53 alpha:0.95].CGColor;
    self.crosshairLayer.lineWidth = 2.0;
    UIBezierPath* ch = [UIBezierPath bezierPath];
    [ch moveToPoint:CGPointMake(c.x - 10, c.y)];
    [ch addLineToPoint:CGPointMake(c.x + 10, c.y)];
    [ch moveToPoint:CGPointMake(c.x, c.y - 10)];
    [ch addLineToPoint:CGPointMake(c.x, c.y + 10)];
    self.crosshairLayer.path = ch.CGPath;
    [self.overlayWindow.layer addSublayer:self.crosshairLayer];
}

- (void)setupBubble {
    self.bubbleBtn = [UIButton buttonWithType:UIButtonTypeCustom];
    self.bubbleBtn.frame = CGRectMake(20, 140, 52, 52);
    self.bubbleBtn.layer.cornerRadius = 26;
    self.bubbleBtn.layer.borderWidth = 2.0;
    self.bubbleBtn.layer.borderColor = [UIColor colorWithRed:0 green:0.94 blue:1 alpha:1].CGColor;
    self.bubbleBtn.backgroundColor = [UIColor colorWithRed:0.05 green:0.07 blue:0.11 alpha:0.92];
    [self.bubbleBtn setTitle:@"H" forState:UIControlStateNormal];
    [self.bubbleBtn setTitleColor:[UIColor colorWithRed:0 green:0.94 blue:1 alpha:1] forState:UIControlStateNormal];
    self.bubbleBtn.titleLabel.font = [UIFont boldSystemFontOfSize:20];
    [self.bubbleBtn addTarget:self action:@selector(toggleMenu) forControlEvents:UIControlEventTouchUpInside];

    UIPanGestureRecognizer* pan = [[UIPanGestureRecognizer alloc] initWithTarget:self action:@selector(dragBubble:)];
    [self.bubbleBtn addGestureRecognizer:pan];
    [self.overlayWindow addSubview:self.bubbleBtn];
}

- (void)dragBubble:(UIPanGestureRecognizer*)pan {
    CGPoint delta = [pan translationInView:self.overlayWindow];
    self.bubbleBtn.center = CGPointMake(self.bubbleBtn.center.x + delta.x, self.bubbleBtn.center.y + delta.y);
    [pan setTranslation:CGPointZero inView:self.overlayWindow];
}

- (void)setupMenuPanel:(CGRect)bounds {
    CGFloat w = 310, h = 360;
    self.menuPanel = [[UIView alloc] initWithFrame:CGRectMake((bounds.size.width - w) / 2, (bounds.size.height - h) / 2, w, h)];
    self.menuPanel.backgroundColor = [UIColor colorWithRed:0.05 green:0.07 blue:0.11 alpha:0.95];
    self.menuPanel.layer.cornerRadius = 18;
    self.menuPanel.layer.borderWidth = 1.5;
    self.menuPanel.layer.borderColor = [UIColor colorWithRed:0 green:0.94 blue:1 alpha:0.65].CGColor;
    self.menuPanel.hidden = YES;

    uintptr_t base = 0;
    intptr_t slide = ios_sec::getUnitySlide(&base);

    UILabel* title = [[UILabel alloc] initWithFrame:CGRectMake(16, 14, 240, 24)];
    title.text = @"HYDROGEN FF iOS • VIP";
    title.textColor = [UIColor colorWithRed:0 green:0.94 blue:1 alpha:1];
    title.font = [UIFont boldSystemFontOfSize:15];
    [self.menuPanel addSubview:title];

    UILabel* sub = [[UILabel alloc] initWithFrame:CGRectMake(16, 38, 278, 16)];
    sub.text = [NSString stringWithFormat:@"ASLR Slide: 0x%lx", (long)slide];
    sub.textColor = [UIColor colorWithRed:0 green:1 blue:0.53 alpha:1];
    sub.font = [UIFont systemFontOfSize:11];
    [self.menuPanel addSubview:sub];

    UIButton* closeBtn = [UIButton buttonWithType:UIButtonTypeCustom];
    closeBtn.frame = CGRectMake(w - 42, 10, 32, 32);
    [closeBtn setTitle:@"✕" forState:UIControlStateNormal];
    [closeBtn setTitleColor:[UIColor whiteColor] forState:UIControlStateNormal];
    [closeBtn addTarget:self action:@selector(toggleMenu) forControlEvents:UIControlEventTouchUpInside];
    [self.menuPanel addSubview:closeBtn];

    [self addRow:@"Círculo FOV" y:72 on:self.fovOn action:@selector(toggleFov:)];
    [self addRow:@"Mira Customizada" y:122 on:self.crosshairOn action:@selector(toggleCrosshair:)];
    [self addRow:@"Aimbot / Headlock" y:172 on:self.aimbotOn action:@selector(toggleAimbot:)];
    [self addRow:@"ESP / Wallhack" y:222 on:self.espOn action:@selector(toggleEsp:)];

    [self.overlayWindow addSubview:self.menuPanel];
}

- (void)addRow:(NSString*)label y:(CGFloat)y on:(BOOL)isOn action:(SEL)sel {
    UILabel* lbl = [[UILabel alloc] initWithFrame:CGRectMake(16, y, 200, 32)];
    lbl.text = label;
    lbl.textColor = [UIColor whiteColor];
    lbl.font = [UIFont boldSystemFontOfSize:13];
    [self.menuPanel addSubview:lbl];

    UISwitch* sw = [[UISwitch alloc] initWithFrame:CGRectMake(242, y, 50, 32)];
    sw.on = isOn;
    sw.onTintColor = [UIColor colorWithRed:0 green:0.94 blue:1 alpha:1];
    [sw addTarget:self action:sel forControlEvents:UIControlEventValueChanged];
    [self.menuPanel addSubview:sw];
}

- (void)toggleFov:(UISwitch*)sw {
    self.fovOn = sw.isOn;
    self.fovLayer.hidden = !sw.isOn;
}

- (void)toggleCrosshair:(UISwitch*)sw {
    self.crosshairOn = sw.isOn;
    self.crosshairLayer.hidden = !sw.isOn;
}

- (void)toggleAimbot:(UISwitch*)sw {
    self.aimbotOn = sw.isOn;
}

- (void)toggleEsp:(UISwitch*)sw {
    self.espOn = sw.isOn;
}

- (void)toggleMenu {
    self.menuPanel.hidden = !self.menuPanel.hidden;
}

@end

__attribute__((constructor))
static void hydrogen_ios_entry() {
    dispatch_after(dispatch_time(DISPATCH_TIME_NOW, (int64_t)(2 * NSEC_PER_SEC)), dispatch_get_main_queue(), ^{
        [[HydrogenOverlayController shared] show];
    });
}
