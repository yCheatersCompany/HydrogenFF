// language: Objective-C++, file: main.mm, target: iOS 14+ arm64 standalone app entry
#import <UIKit/UIKit.h>

@interface HydrogenAppDelegate : UIResponder <UIApplicationDelegate>
@property (nonatomic, strong) UIWindow* window;
@end

@implementation HydrogenAppDelegate

- (BOOL)application:(UIApplication*)application didFinishLaunchingWithOptions:(NSDictionary*)launchOptions {
    self.window = [[UIWindow alloc] initWithFrame:[UIScreen mainScreen].bounds];
    UIViewController* vc = [[UIViewController alloc] init];
    vc.view.backgroundColor = [UIColor colorWithRed:0.04 green:0.05 blue:0.08 alpha:1.0];

    UILabel* title = [[UILabel alloc] initWithFrame:CGRectMake(24, 90, vc.view.bounds.size.width - 48, 36)];
    title.text = @"HYDROGEN FF iOS • VIP";
    title.textColor = [UIColor colorWithRed:0 green:0.94 blue:1 alpha:1];
    title.font = [UIFont boldSystemFontOfSize:24];
    [vc.view addSubview:title];

    UILabel* desc = [[UILabel alloc] initWithFrame:CGRectMake(24, 134, vc.view.bounds.size.width - 48, 90)];
    desc.text = @"Painel iOS ativo.\nToque no botão flutuante 'H' para abrir o menu.\nPara injetar no Free Fire, use HydrogenFF.dylib via Sideloadly/AltStore/TrollStore.";
    desc.textColor = [UIColor colorWithWhite:0.75 alpha:1.0];
    desc.font = [UIFont systemFontOfSize:14];
    desc.numberOfLines = 0;
    [vc.view addSubview:desc];

    self.window.rootViewController = vc;
    [self.window makeKeyAndVisible];
    return YES;
}

@end

int main(int argc, char* argv[]) {
    @autoreleasepool {
        return UIApplicationMain(argc, argv, nil, NSStringFromClass([HydrogenAppDelegate class]));
    }
}
