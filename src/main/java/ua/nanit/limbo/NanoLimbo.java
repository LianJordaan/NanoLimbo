/*
 * Copyright (C) 2020 Nan1t
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package ua.nanit.limbo;

import ua.nanit.limbo.server.LimboServer;
import ua.nanit.limbo.server.Log;
import ua.nanit.limbo.world.schematic.LimboWorld;
import java.nio.file.Paths;

public final class NanoLimbo {

    public static void main(String[] args) {
        try {
            if (args.length == 2 && args[0].equals("--validate-release")) {
                LimboWorld world = LimboWorld.load(Paths.get(args[1]));
                System.out.println("Validated Limbo release: " + world.schematic().width() + "x"
                        + world.schematic().height() + "x" + world.schematic().length());
                return;
            }
            if (args.length != 0) throw new IllegalArgumentException("Unknown command-line arguments");
            new LimboServer().start();
        } catch (Exception e) {
            Log.error("Cannot start server: ", e);
            System.exit(1);
        }
    }
}
