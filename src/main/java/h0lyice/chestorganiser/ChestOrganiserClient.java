package h0lyice.chestorganiser;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

public final class ChestOrganiserClient implements ClientModInitializer {
	private static final String KEY_CATEGORY = "key.category.chestorganiser";
	private static final String KEY_ID = "key.chestorganiser.sort";
	private static final String PREFIX = "[chest-organiser] ";

	private static KeyBinding sortKey;
	private static boolean sortKeyDownLastTick = false;

	@Override
	public void onInitializeClient() {
		sortKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
			KEY_ID,
			InputUtil.Type.KEYSYM,
			GLFW.GLFW_KEY_O,
			KEY_CATEGORY
		));

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.player == null) {
				return;
			}

			boolean downNow = InputUtil.isKeyPressed(
				mc.getWindow().getHandle(),
				sortKey.getDefaultKey().getCode());

			// Rising edge detection for key down
			if (downNow && !sortKeyDownLastTick) {
				boolean ok = ContainerOrganiser.trySortOpenContainer(mc);
				if (!ok) {
					sendMsg("No chest-like container open");
				}
			}

			sortKeyDownLastTick = downNow;
		});
	}

	public static void sendMsg(String message) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player != null) {
			Text msg = Text.literal(PREFIX + message).formatted(Formatting.GRAY);
			mc.player.sendMessage(msg, false);
		}
	}
}
