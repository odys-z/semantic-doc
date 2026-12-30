const path = require("path");
const webpack = require("webpack");

/**
 * npm run build: the release, dist/resource-directory.min.js, listing html-service's update list (src/default-tier.ts);
 * npm run build:dev (--env dev): the same file, listing the test data (test/stub-tier.ts) - rebuild before packing.
 */
module.exports = (env = {}) => ({
  mode: "production",
  entry: "./src/resource-directory.ts",
  output: {
    filename: "resource-directory.min.js",
    path: path.resolve(__dirname, "dist"),
    library: {
      name: "ResourceDirectory",
      type: "umd",
      export: "ResourceDirectory",
    },
    globalObject: "this",
  },
  target: ["web", "es5"],
  resolve: {
    extensions: [".ts", ".js"],
  },
  module: {
    rules: [
      {
        test: /\.[jt]s$/,
        // @anclient/semantier is published as TypeScript sources: compiled to ES5 here too
        exclude: /node_modules[\\/](?!@anclient[\\/]semantier[\\/])/,
        use: {
          loader: "babel-loader",
          options: {
            presets: [
              [
                "@babel/preset-env",
                {
                  targets: {
                    ie: "9",
                    ios: "6",
                  },
                  forceAllTransforms: true,
                  modules: false,
                },
              ],
              "@babel/preset-typescript",
            ],
            // Promise, Object.assign, Object.entries ... of core-js, imported where used, for the same targets:
            // preset-env only rewrites syntax. fetch and AbortController: @anclient/semantier/legacy, imported
            // first by src/resource-directory.ts. As semantier's example, test/legacy/webpack.legacy.config.js
            plugins: [
              ["polyfill-corejs3", { method: "usage-global", targets: { ie: "9", ios: "6" } }],
            ],
          },
        },
      },
    ],
  },
  plugins: env.dev
    ? [new webpack.NormalModuleReplacementPlugin(/[\\/]default-tier$/, path.resolve(__dirname, "test", "stub-tier.ts"))]
    : [],
  optimization: {
    minimize: true,
  },
});
